"""AxonBase as an Agno vector database.

    from axonbase.agno import AxonBaseVectorDb

    knowledge = Knowledge(vector_db=AxonBaseVectorDb(password="...", embedder=OpenAIEmbedder()))

Without an ``embedder`` the database generates the vectors (``DEFINE EMBEDDING``).
Requires ``pip install 'axonbase-sdk[agno]'``.
"""

import hashlib
from typing import Any

try:
    from agno.knowledge.document import Document
    from agno.vectordb.base import VectorDb
    from agno.vectordb.search import SearchType
except ImportError as error:  # pragma: no cover - depends on the environment
    raise ImportError("Agno support requires: pip install 'axonbase-sdk[agno]'") from error

from .store import AxonBaseStore, Condition, Hit, _Embedder, metadata_path

__all__ = ["AxonBaseVectorDb"]

_COMPARISONS = {"EQ": "=", "NEQ": "!=", "GT": ">", "GTE": ">=", "LT": "<", "LTE": "<="}


class AxonBaseVectorDb(VectorDb):
    """Agno ``VectorDb`` over one AxonBase table, synchronous and asynchronous.

    Accepts every option of :class:`axonbase.store.AxonBaseStore` (``url``, ``password``, ``namespace``,
    ``database``, ``distance``...), or a ``store`` already built.
    """

    def __init__(
        self,
        url: str | None = None,
        *,
        table: str = "agno_documents",
        embedder: Any = None,
        store: AxonBaseStore | None = None,
        name: str | None = None,
        description: str | None = None,
        id: str | None = None,
        similarity_threshold: float | None = None,
        reranker: Any = None,
        **options: Any,
    ) -> None:
        self.store = store or AxonBaseStore(url, table=table, embedder=embedder, **options)
        super().__init__(id=id or f"axonbase:{self.store.database}:{self.store.table}",
                         name=name or self.store.table, description=description,
                         similarity_threshold=similarity_threshold)
        self.embedder = embedder
        self.search_type = SearchType.vector
        self._reranker = reranker

    # ------------------------------------------------------------------ table

    def create(self) -> None:
        self.store._sync(self.store._create_table())

    async def async_create(self) -> None:
        await self.store._async(self.store._create_table())

    def exists(self) -> bool:
        return self.store.exists()

    async def async_exists(self) -> bool:
        return await self.store.aexists()

    def drop(self) -> None:
        self.store.drop()

    async def async_drop(self) -> None:
        await self.store.adrop()

    def delete(self) -> bool:
        self.store.clear()
        return True

    def optimize(self) -> None:
        """The index is maintained by the database on every write."""

    def get_count(self) -> int:
        return self.store.count()

    def get_supported_search_types(self) -> list[str]:
        return [SearchType.vector.value]

    # ------------------------------------------------------------------ writing

    def _rows(self, content_hash, documents, filters, user_id) -> dict[str, Any]:
        ids, texts, metadatas, extra, seen = [], [], [], [], {}
        for document in documents:
            text = document.content.replace("\x00", "�")
            base = document.id or hashlib.md5(text.encode()).hexdigest()
            record_id = hashlib.md5(f"{base}_{content_hash}_{user_id or ''}".encode()).hexdigest()
            seen[record_id] = seen.get(record_id, -1) + 1
            if seen[record_id]:
                record_id = hashlib.md5(f"{record_id}_{seen[record_id]}".encode()).hexdigest()
            ids.append(record_id)
            texts.append(text)
            metadatas.append({**(document.meta_data or {}), **(filters or {})})
            extra.append({"name": document.name, "content_id": document.content_id,
                          "content_hash": content_hash, "user_id": user_id})
        return {"texts": texts, "metadatas": metadatas, "ids": ids, "extra": extra}

    def _vectors(self, documents) -> list | None:
        """Vectors the documents already carry plus the ones still missing; ``None`` leaves them to the database."""
        missing = [document for document in documents if not document.embedding]
        if missing and self.embedder is None:
            if len(missing) != len(documents):
                raise ValueError("without an embedder, either every document has an embedding or none does")
            return None
        if missing:
            vectors = _Embedder(self.embedder).documents([d.content for d in missing], self.store._sync)
            for document, vector in zip(missing, vectors):
                document.embedding = vector
        return [document.embedding for document in documents]

    async def _avectors(self, documents) -> list | None:
        missing = [document for document in documents if not document.embedding]
        if missing and self.embedder is None:
            return self._vectors(documents)
        if missing:
            vectors = await _Embedder(self.embedder).adocuments([d.content for d in missing])
            for document, vector in zip(missing, vectors):
                document.embedding = vector
        return [document.embedding for document in documents]

    def insert(self, content_hash, documents, filters=None, user_id=None) -> None:
        if documents:
            vectors = self._vectors(documents)
            self.store.add_texts(**self._rows(content_hash, documents, filters, user_id), vectors=vectors)

    async def async_insert(self, content_hash, documents, filters=None, user_id=None) -> None:
        if documents:
            vectors = await self._avectors(documents)
            await self.store.aadd_texts(**self._rows(content_hash, documents, filters, user_id), vectors=vectors)

    def upsert_available(self) -> bool:
        return True

    def upsert(self, content_hash, documents, filters=None, user_id=None) -> None:
        # primeiro grava, depois apaga o que sobrou: uma falha no meio não perde o que estava gravado
        self.insert(content_hash, documents, filters, user_id)
        if self.store.exists():
            self.store.delete(filter=self._stale(content_hash, documents, user_id))

    async def async_upsert(self, content_hash, documents, filters=None, user_id=None) -> None:
        await self.async_insert(content_hash, documents, filters, user_id)
        if await self.store.aexists():
            await self.store.adelete(filter=self._stale(content_hash, documents, user_id))

    def _stale(self, content_hash, documents, user_id) -> Condition:
        """The rows of this content and owner that the new version no longer has."""
        owner = _owner_condition("content_hash", content_hash, user_id)
        ids = self._rows(content_hash, documents, None, user_id)["ids"]
        if not ids:
            return owner
        keys = ", ".join(self.store._key(record_id) for record_id in ids)
        return Condition(f"{owner.sql} AND NOT (id IN [{keys}])", owner.vars)

    def update_metadata(self, content_id: str, metadata: dict[str, Any]) -> None:
        if metadata and self.store.exists():
            self.store._sync(self.store._update(Condition("content_id = $cid", {"cid": content_id}), metadata))

    # ------------------------------------------------------------------ searching

    def search(self, query: str, limit: int = 5, filters: Any = None, user_id: str | None = None) -> list[Document]:
        condition = _search_condition(filters, user_id)
        return self._documents(query, self.store.search(query, limit, condition))

    async def async_search(self, query: str, limit: int = 5, filters: Any = None,
                           user_id: str | None = None) -> list[Document]:
        condition = _search_condition(filters, user_id)
        return self._documents(query, await self.store.asearch(query, limit, condition))

    def _documents(self, query: str, hits: list[Hit]) -> list[Document]:
        if self.similarity_threshold is not None:
            hits = [hit for hit in hits if hit.score >= self.similarity_threshold]
        documents = [
            Document(id=hit.id, content=hit.text, name=hit.fields.get("name"), meta_data=hit.metadata,
                     content_id=hit.fields.get("content_id"), embedder=self.embedder)
            for hit in hits
        ]
        reranker = self.reranker
        return reranker.rerank(query=query, documents=documents) if reranker and documents else documents

    # ------------------------------------------------------------------ existence and removal

    def _has(self, condition: Condition) -> bool:
        return self.store.exists() and self.store.count(condition) > 0

    def name_exists(self, name: str) -> bool:
        return self._has(Condition("name = $v", {"v": name}))

    async def async_name_exists(self, name: str) -> bool:
        return await self.store.aexists() and await self.store.acount(Condition("name = $v", {"v": name})) > 0

    def id_exists(self, id: str) -> bool:
        return bool(self.store.get([id]))

    def content_hash_exists(self, content_hash: str, user_id: str | None = None) -> bool:
        return self._has(_owner_condition("content_hash", content_hash, user_id))

    def delete_by_id(self, id: str) -> bool:
        return self.store.delete([id]) > 0

    def delete_by_name(self, name: str) -> bool:
        return self.store.delete(filter=Condition("name = $v", {"v": name})) > 0

    def delete_by_metadata(self, metadata: dict[str, Any]) -> bool:
        return self.store.delete(filter=metadata) > 0 if metadata else False

    def delete_by_content_id(self, content_id: str, user_id: str | None = None) -> bool:
        sql, variables = "content_id = $v", {"v": content_id}
        if user_id is not None:
            sql, variables = f"{sql} AND {_OWNED}", {**variables, "owner": user_id}
        return self.store.delete(filter=Condition(sql, variables)) > 0


# o adaptador da 1.1.1 guardava o dono em metadata.user_id: essas linhas continuam sendo só dele
_OWNED = "(user_id = $owner OR metadata.user_id = $owner)"
_SHARED = "(user_id = null AND metadata.user_id = null)"


def _owner_condition(column: str, value: str, user_id: str | None) -> Condition:
    """Rows of one owner; ``None`` is the shared bucket, never everybody's."""
    if user_id is None:
        return Condition(f"{column} = $v AND {_SHARED}", {"v": value})
    return Condition(f"{column} = $v AND {_OWNED}", {"v": value, "owner": user_id})


def _search_condition(filters: Any, user_id: str | None) -> Condition | None:
    parts: list[str] = []
    variables: dict[str, Any] = {}

    def bind(value: Any) -> str:
        name = f"a{len(variables)}"
        variables[name] = value
        return f"${name}"

    def translate(expression: Any) -> str:
        node = expression if isinstance(expression, dict) else expression.to_dict()
        operator = node["op"]
        if operator in ("AND", "OR"):
            joined = f" {operator} ".join(translate(child) for child in node["conditions"])
            return f"({joined})"
        if operator == "NOT":
            return f"NOT ({translate(node['condition'])})"
        field = metadata_path(node["key"])
        if operator in _COMPARISONS:
            return f"{field} {_COMPARISONS[operator]} {bind(node['value'])}"
        if operator == "IN":
            return f"{field} IN {bind(list(node['values']))}"
        if operator == "CONTAINS":
            return f"{field} CONTAINS {bind(node['value'])}"
        if operator == "STARTSWITH":
            return f"string::starts_with({field}, {bind(node['value'])})"
        raise ValueError(f"unsupported filter operator: {operator}")

    if isinstance(filters, dict):
        for key, value in filters.items():
            operator = "IN" if isinstance(value, (list, tuple, set)) else "EQ"
            parts.append(translate({"op": operator, "key": key, "value": value,
                                    "values": value if operator == "IN" else None}))
    elif filters:
        parts.extend(translate(expression) for expression in filters)
    if user_id is not None:
        owner = bind(user_id)
        parts.append(f"(user_id = {owner} OR metadata.user_id = {owner} OR {_SHARED})")
    return Condition(" AND ".join(parts), variables) if parts else None
