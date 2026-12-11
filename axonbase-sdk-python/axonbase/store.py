"""A document store with similarity search, usable from synchronous and asynchronous code.

    store = AxonBaseStore(password="...", embedder=my_embeddings)
    store.add_texts(["The backup runs every day at 2 a.m."])
    store.search("when does the backup run?")

The connection, the table and the vector index are created on first use. Without ``embedder`` the database
generates the vectors itself, from a ``DEFINE EMBEDDING`` (see :meth:`AxonBaseStore.define_embedding`).
"""

import asyncio
import inspect
import os
import re
import threading
import uuid
from dataclasses import dataclass, field
from math import isfinite
from typing import Any, Mapping, Sequence

from .client import Axon
from .errors import AxonSdkError
from .literals import quote_literal

_NAME = re.compile(r"[A-Za-z_][A-Za-z0-9_]*")
_PATH = re.compile(r"[A-Za-z_][A-Za-z0-9_]*(\.[A-Za-z_][A-Za-z0-9_]*)*")
_DISTANCES = ("cosine", "euclidean", "manhattan")
_EXTRA_FIELDS = ("name", "content_id", "content_hash", "user_id")
_CONCURRENT_WRITES = 16


@dataclass(frozen=True)
class Hit:
    """One stored document. ``score`` grows with similarity; both are ``None`` outside a search."""

    id: str
    text: str
    metadata: dict[str, Any] = field(default_factory=dict)
    score: float | None = None
    distance: float | None = None
    fields: dict[str, Any] = field(default_factory=dict)
    vector: list[float] | None = None


@dataclass(frozen=True)
class Condition:
    """A ``WHERE`` fragment and the parameters it uses."""

    sql: str
    vars: dict[str, Any] = field(default_factory=dict)


def metadata_path(key: str) -> str:
    if not isinstance(key, str) or not _PATH.fullmatch(key):
        raise ValueError(f"invalid filter key {key!r}: use letters, digits, underscores and dots")
    return f"metadata.{key}"


def dict_condition(filter: Mapping[str, Any] | None) -> Condition | None:
    """``{"color": "blue", "year": [2024, 2025]}``: equality, or membership for a list."""
    if filter is None or isinstance(filter, Condition):
        return filter
    if not isinstance(filter, Mapping):
        raise TypeError("filter must be a dictionary of metadata values")
    parts, variables = [], {}
    for index, (key, value) in enumerate(filter.items()):
        name = f"f{index}"
        if isinstance(value, (list, tuple, set)):
            parts.append(f"{metadata_path(key)} IN ${name}")
            variables[name] = list(value)
        else:
            parts.append(f"{metadata_path(key)} = ${name}")
            variables[name] = value
    return Condition(" AND ".join(parts), variables) if parts else None


class _Embedder:
    """Any common embedding object, or a function ``text -> vector``, behind one interface.

    Synchronous calls use the object's synchronous methods and asynchronous calls its asynchronous ones, in the
    caller's own event loop, because async HTTP clients cannot move between loops.
    """

    def __init__(self, source: Any) -> None:
        self.source = source

    def _method(self, *names: str):
        for name in names:
            method = getattr(self.source, name, None)
            if callable(method):
                return method
        return None

    def documents(self, texts: list[str], run) -> list[list[float]]:
        batch = self._method("embed_documents")
        if batch:
            return _vectors(_resolve(batch(texts), run))
        one = self._method("get_embedding", "embed_query")
        if one is None and callable(self.source):
            one = self.source
        if one is None:
            raise TypeError(f"{type(self.source).__name__} is not an embedder")
        return _vectors([_resolve(one(text), run) for text in texts])

    def query(self, text: str, run) -> list[float]:
        one = self._method("embed_query", "get_embedding")
        if one:
            return list(_resolve(one(text), run))
        return self.documents([text], run)[0]

    async def adocuments(self, texts: list[str]) -> list[list[float]]:
        batch = self._method("aembed_documents")
        if batch:
            return _vectors(await batch(texts))
        one = self._method("async_get_embedding")
        if one:
            return _vectors([await one(text) for text in texts])
        batch = self._method("embed_documents")
        if batch and inspect.iscoroutinefunction(batch):
            return _vectors(await batch(texts))
        return [await self._acall(text) for text in texts] if not batch else _vectors(
            await asyncio.to_thread(batch, texts))

    async def aquery(self, text: str) -> list[float]:
        one = self._method("aembed_query", "async_get_embedding")
        if one:
            return list(await one(text))
        return await self._acall(text)

    async def _acall(self, text: str) -> list[float]:
        one = self._method("embed_query", "get_embedding") or (self.source if callable(self.source) else None)
        if one is None:
            return (await self.adocuments([text]))[0]
        if inspect.iscoroutinefunction(one):
            return list(await one(text))
        result = await asyncio.to_thread(one, text)
        return list(await result if inspect.isawaitable(result) else result)


def _resolve(value: Any, run) -> Any:
    return run(value) if inspect.isawaitable(value) else value


def _vectors(values) -> list[list[float]]:
    return [list(value) for value in values]


class AxonBaseStore:
    """Documents in one AxonBase table, searched by similarity.

    Every operation has a synchronous form and an ``a``-prefixed asynchronous one; both are safe inside a
    running event loop. ``url``, ``user`` and ``password`` default to ``AXON_URL``, ``AXON_USER`` and
    ``AXON_PASSWORD``.
    """

    def __init__(
        self,
        url: str | None = None,
        *,
        user: str | None = None,
        password: str | None = None,
        namespace: str = "app",
        database: str = "main",
        table: str = "documents",
        embedder: Any = None,
        embedding_name: str = "default",
        text_field: str = "content",
        vector_field: str = "embedding",
        distance: str = "cosine",
        client: Axon | None = None,
    ) -> None:
        for label, value in (("table", table), ("text_field", text_field), ("vector_field", vector_field),
                             ("embedding_name", embedding_name)):
            if not isinstance(value, str) or not _NAME.fullmatch(value):
                raise ValueError(f"{label} must contain only letters, digits and underscores: {value!r}")
        if distance not in _DISTANCES:
            raise ValueError(f"distance must be one of: {', '.join(_DISTANCES)}")
        self.url = _websocket_url(url or os.getenv("AXON_URL") or "ws://127.0.0.1:8000/rpc/ws")
        self.user = user or os.getenv("AXON_USER") or "root"
        self._password = password if password is not None else os.getenv("AXON_PASSWORD")
        self.namespace = namespace
        self.database = database
        self.table = table
        self.embedder = embedder
        self.embedding_name = embedding_name
        self.text_field = text_field
        self.vector_field = vector_field
        self.distance = distance
        self._embed = None if embedder is None else _Embedder(embedder)
        self._client = client
        self._axon: Axon | None = client
        self._loop: asyncio.AbstractEventLoop | None = None
        self._thread: threading.Thread | None = None
        self._start = threading.Lock()
        self._connecting: asyncio.Lock | None = None
        self._dimensions: int | None = None
        self._ready = False

    # ------------------------------------------------------------------ connection

    def _sync(self, coroutine):
        if self._client is not None:
            coroutine.close()
            raise NotImplementedError(
                "This store uses a client you connected, which only works asynchronously: use the a* methods, "
                "or build the store with url and password to also call it synchronously.")
        try:
            running = asyncio.get_running_loop()
        except RuntimeError:
            running = None
        if running is not None and running is self._loop:
            coroutine.close()
            raise RuntimeError("a synchronous method cannot be called from the store's own event loop")
        return self._submit(coroutine).result()

    def _submit(self, coroutine):
        # sob a mesma trava do close: o que foi aceito antes dele é cancelado por ele, nunca fica sem resposta
        with self._start:
            if self._loop is None:
                self._loop = asyncio.new_event_loop()
                self._thread = threading.Thread(target=self._loop.run_forever, name="axonbase-store", daemon=True)
                self._thread.start()
            return asyncio.run_coroutine_threadsafe(coroutine, self._loop)

    async def _async(self, coroutine):
        if self._client is not None:
            return await coroutine
        return await asyncio.wrap_future(self._submit(coroutine))

    async def _connection(self) -> Axon:
        if self._axon is not None:
            return self._axon
        if self._connecting is None:
            self._connecting = asyncio.Lock()
        async with self._connecting:
            if self._axon is None:
                axon = await Axon.connect(self.url)
                try:
                    if self._password:
                        await axon.authenticate(await axon.signin(self.user, self._password))
                    await axon.use(self.namespace, self.database)
                except BaseException:
                    await axon.close()
                    raise
                self._axon = axon
        return self._axon

    async def _query(self, sql: str, variables: dict[str, Any] | None = None) -> Any:
        axon = await self._connection()
        try:
            return await axon.query(sql, variables)
        except AxonSdkError as error:
            # sessão vencida: o servidor recusou sem executar, então entrar de novo e repetir é seguro
            if self._client is not None or not self._password or "não autenticado" not in str(error):
                raise
            await axon.authenticate(await axon.signin(self.user, self._password))
            return await axon.query(sql, variables)

    def run(self, sql: str, variables: dict[str, Any] | None = None) -> Any:
        """Run any AxonQL statement on the store's connection."""
        return self._sync(self._query(sql, variables))

    async def arun(self, sql: str, variables: dict[str, Any] | None = None) -> Any:
        return await self._async(self._query(sql, variables))

    def close(self) -> None:
        """Close the connection. Calls still waiting in other threads are cancelled; a later call reconnects."""
        if self._client is not None:
            return
        with self._start:
            if self._loop is None:
                return
            loop, thread = self._loop, self._thread
            closing = asyncio.run_coroutine_threadsafe(self._shutdown(self._axon), loop)
            self._loop = self._thread = self._axon = self._connecting = None
            self._ready = False
        try:
            closing.result(timeout=10)
        finally:
            loop.call_soon_threadsafe(loop.stop)
            thread.join(timeout=5)
            if not thread.is_alive():
                loop.close()

    @staticmethod
    async def _shutdown(axon: Axon | None) -> None:
        pending = [task for task in asyncio.all_tasks() if task is not asyncio.current_task()]
        for task in pending:
            task.cancel()
        await asyncio.gather(*pending, return_exceptions=True)
        if axon is not None:
            await axon.close()

    async def aclose(self) -> None:
        if self._client is None:
            await asyncio.to_thread(self.close)

    def __enter__(self):
        return self

    def __exit__(self, *exc):
        self.close()

    async def __aenter__(self):
        return self

    async def __aexit__(self, *exc):
        await self.aclose()

    # ------------------------------------------------------------------ schema

    def define_embedding(self, url: str, *, model: str, dimensions: int, key_env: str | None = None) -> None:
        """Tell the database how to generate vectors. ``key_env`` names a variable of the *server*."""
        self._sync(self._define_embedding(url, model, dimensions, key_env))

    async def adefine_embedding(self, url: str, *, model: str, dimensions: int, key_env: str | None = None) -> None:
        await self._async(self._define_embedding(url, model, dimensions, key_env))

    async def _define_embedding(self, url: str, model: str, dimensions: int, key_env: str | None) -> None:
        sql = (f"DEFINE EMBEDDING {self.embedding_name} PROVIDER http URL {quote_literal(url)} "
               f"MODEL {quote_literal(model)} DIMENSION {int(dimensions)}")
        if key_env:
            sql += f" KEY ENV {quote_literal(key_env)}"
        await self._query(sql)

    async def _table_info(self) -> dict[str, Any] | None:
        info = await self._query("INFO FOR DATABASE")
        if self.table not in (info.get("tables") or []):
            return None
        return (info.get("details") or {}).get(self.table) or {}

    def _index_dimension(self, table: dict[str, Any]) -> int | None:
        for index in (table.get("indexes") or {}).values():
            if index.get("columns") == [self.vector_field] and index.get("vector_dimension"):
                return int(index["vector_dimension"])
        return None

    async def _database_dimensions(self) -> int:
        info = await self._query("INFO FOR DATABASE")
        definition = (info.get("embeddings") or {}).get(self.embedding_name)
        if not definition:
            raise ValueError(
                f"the database has no embedding named {self.embedding_name!r}: call define_embedding(url, "
                "model=..., dimensions=...) once, or pass embedder=... to generate the vectors in Python")
        return int(definition["dimension"] if "dimension" in definition else definition["dimensions"])

    async def _create_table(self) -> None:
        """The table alone: the index needs the dimension, which the first write brings."""
        if await self._table_info() is None:
            await self._query(f"DEFINE TABLE {self.table} SCHEMALESS")

    async def _prepare(self, dimensions: int) -> None:
        """Create what is missing before a write. Nothing that exists is redefined.

        Checked on every batch: another process may have dropped the table.
        """
        table = await self._table_info()
        if table is None:
            await self._query(f"DEFINE TABLE {self.table} SCHEMALESS")
            table = {}
        existing = self._index_dimension(table)
        if existing is not None and existing != dimensions:
            raise ValueError(
                f"table {self.table} holds vectors of {existing} dimensions, but the embeddings have {dimensions}")
        if self._embed is None and self.vector_field not in (table.get("fields") or {}):
            await self._query(
                f"DEFINE FIELD {self.vector_field} ON TABLE {self.table} TYPE vector<{dimensions}> "
                f"EMBEDDING {self.embedding_name} FROM {self.text_field}")
        if existing is None:
            await self._query(
                f"CREATE INDEX {self.table}_{self.vector_field}_hnsw ON TABLE {self.table} "
                f"COLUMNS {self.vector_field} HNSW DIMENSION {dimensions} DIST {self.distance}")
        self._dimensions = dimensions
        self._ready = True

    def _check(self, vector: Sequence[float]) -> list[float]:
        values = _finite(vector)
        if self._dimensions is not None and len(values) != self._dimensions:
            raise ValueError(f"expected {self._dimensions} dimensions, got {len(values)}")
        return values

    # ------------------------------------------------------------------ writing

    def _records(self, texts, metadatas, ids, extra) -> tuple[list[str], list[tuple[str, dict[str, Any]]]]:
        texts = [texts] if isinstance(texts, str) else list(texts)
        metadatas = list(metadatas) if metadatas is not None else [None] * len(texts)
        ids = list(ids) if ids is not None else [None] * len(texts)
        extra = list(extra) if extra is not None else [None] * len(texts)
        if not len(texts) == len(metadatas) == len(ids) == len(extra):
            raise ValueError("texts, metadatas and ids must have the same length")
        records = []
        for text, metadata, record_id, fields in zip(texts, metadatas, ids, extra):
            if not isinstance(text, str):
                raise TypeError("every text must be a string")
            record_id = uuid.uuid4().hex if record_id is None else str(record_id)
            content = {self.text_field: text, "metadata": dict(metadata or {})}
            content.update({key: value for key, value in (fields or {}).items() if value is not None})
            records.append((record_id, content))
        for record_id, _ in records:
            self._key(record_id)
        return [record_id for record_id, _ in records], records

    def _key(self, record_id: str) -> str:
        record_id = str(record_id)
        if not record_id or "|" in record_id:
            raise ValueError(f"a record id cannot be empty or contain '|': {record_id!r}")
        number = (record_id.isascii() and record_id.isdigit() and len(record_id) < 19
                  and str(int(record_id)) == record_id)
        return f"{self.table}:{record_id if number else quote_literal(record_id)}"

    async def _write(self, records, vectors) -> None:
        if vectors is None:
            await self._prepare(await self._database_dimensions())
        else:
            if len(vectors) != len(records):
                raise ValueError("the embedder must return one vector for each text")
            # tudo conferido antes de criar o índice, que fica com a dimensão do primeiro vetor
            checked = [_finite(vector) for vector in vectors]
            if len({len(values) for values in checked}) != 1:
                raise ValueError("every embedding must have the same number of dimensions")
            await self._prepare(len(checked[0]))
            for (_, content), values in zip(records, checked):
                content[self.vector_field] = values
        latest = dict(records)
        pending = list(latest.items())
        for start in range(0, len(pending), _CONCURRENT_WRITES):
            await asyncio.gather(*[
                self._query(f"UPSERT {self._key(record_id)} CONTENT $doc", {"doc": content})
                for record_id, content in pending[start:start + _CONCURRENT_WRITES]
            ])

    def add_texts(self, texts, metadatas=None, ids=None, *, vectors=None, extra=None) -> list[str]:
        """Store texts and return their ids. An existing id is replaced; without ids, new ones are created."""
        ids, records = self._records(texts, metadatas, ids, extra)
        if records:
            if vectors is None and self._embed:
                vectors = self._embed.documents([c[self.text_field] for _, c in records], self._sync)
            self._sync(self._write(records, vectors))
        return ids

    async def aadd_texts(self, texts, metadatas=None, ids=None, *, vectors=None, extra=None) -> list[str]:
        ids, records = self._records(texts, metadatas, ids, extra)
        if records:
            if vectors is None and self._embed:
                vectors = await self._embed.adocuments([c[self.text_field] for _, c in records])
            await self._async(self._write(records, vectors))
        return ids

    # ------------------------------------------------------------------ reading

    def _columns(self, with_vector: bool) -> str:
        columns = ["id", f"{self.text_field} AS body", "metadata", *_EXTRA_FIELDS]
        if with_vector:
            columns.append(f"{self.vector_field} AS vec")
        return ", ".join(columns)

    def _hit(self, row: dict[str, Any]) -> Hit:
        record_id = str(row.get("id", ""))
        prefix = f"{self.table}:"
        distance = row.get("distance")
        score = None
        if distance is not None:
            distance = float(distance)
            score = 1.0 - distance if self.distance == "cosine" else 1.0 / (1.0 + distance)
        metadata = row.get("metadata")
        return Hit(
            id=record_id[len(prefix):] if record_id.startswith(prefix) else record_id,
            text=row.get("body") or "",
            metadata=metadata if isinstance(metadata, dict) else {},
            score=score,
            distance=distance,
            fields={key: row[key] for key in _EXTRA_FIELDS if row.get(key) is not None},
            vector=row.get("vec"),
        )

    async def _search_vector(self, vector, k, condition: Condition | None, with_vector: bool) -> list[Hit]:
        if k <= 0:
            raise ValueError("k must be positive")
        vector = self._check(vector)
        measure = f"vector::distance::{self.distance}({self.vector_field}, $query_vector)"
        where = f"{self.vector_field} != null"
        if condition:
            where += f" AND ({condition.sql})"
        rows = _rows(await self._query(
            f"SELECT {self._columns(with_vector)}, {measure} AS distance FROM {self.table} "
            f"WHERE {where} ORDER BY {measure} LIMIT {int(k)}",
            {"query_vector": vector, **(condition.vars if condition else {})}))
        return [self._hit(row) for row in rows]

    async def _embed_in_database(self, query: str) -> list[float]:
        await self._database_dimensions()
        return await self._query("RETURN vector::embed($text, $name)",
                                 {"text": query, "name": self.embedding_name})

    def embed_query(self, query: str) -> list[float]:
        if self._embed:
            return self._embed.query(query, self._sync)
        return self._sync(self._embed_in_database(query))

    async def aembed_query(self, query: str) -> list[float]:
        if self._embed:
            return await self._embed.aquery(query)
        return await self._async(self._embed_in_database(query))

    def search_by_vector(self, vector, k: int = 4, filter=None, *, with_vector: bool = False) -> list[Hit]:
        return self._sync(self._search_vector(vector, k, dict_condition(filter), with_vector))

    async def asearch_by_vector(self, vector, k: int = 4, filter=None, *, with_vector: bool = False) -> list[Hit]:
        return await self._async(self._search_vector(vector, k, dict_condition(filter), with_vector))

    def search(self, query: str, k: int = 4, filter=None) -> list[Hit]:
        """The ``k`` documents closest to ``query``, best first. ``filter`` restricts by metadata."""
        condition = dict_condition(filter)
        if not self._sync(self._exists()):
            return []
        return self.search_by_vector(self.embed_query(query), k, condition)

    async def asearch(self, query: str, k: int = 4, filter=None) -> list[Hit]:
        condition = dict_condition(filter)
        if not await self._async(self._exists()):
            return []
        return await self.asearch_by_vector(await self.aembed_query(query), k, condition)

    async def _exists(self) -> bool:
        return self._ready or await self._table_info() is not None

    def exists(self) -> bool:
        return self._sync(self._exists())

    async def aexists(self) -> bool:
        return await self._async(self._exists())

    def _where(self, ids, condition: Condition | None) -> tuple[str, dict[str, Any]]:
        parts, variables = [], {}
        if ids is not None:
            parts.append(f"id IN [{', '.join(self._key(record_id) for record_id in ids)}]")
        if condition:
            parts.append(f"({condition.sql})")
            variables.update(condition.vars)
        return (f" WHERE {' AND '.join(parts)}" if parts else ""), variables

    async def _get(self, ids, condition: Condition | None) -> list[Hit]:
        where, variables = self._where(ids, condition)
        rows = _rows(await self._query(f"SELECT {self._columns(False)} FROM {self.table}{where}", variables))
        hits = [self._hit(row) for row in rows]
        if ids is None:
            return hits
        found = {hit.id: hit for hit in hits}
        return [found[record_id] for record_id in ids if record_id in found]

    def get(self, ids: Sequence[str] | None = None, filter=None) -> list[Hit]:
        """Documents by id (in the order asked) or by metadata."""
        ids = None if ids is None else [str(record_id) for record_id in ids]
        return [] if ids == [] else self._sync(self._get(ids, dict_condition(filter)))

    async def aget(self, ids: Sequence[str] | None = None, filter=None) -> list[Hit]:
        ids = None if ids is None else [str(record_id) for record_id in ids]
        return [] if ids == [] else await self._async(self._get(ids, dict_condition(filter)))

    async def _count(self, condition: Condition | None) -> int:
        where, variables = self._where(None, condition)
        rows = _rows(await self._query(f"SELECT count() AS n FROM {self.table}{where} GROUP ALL", variables))
        return int(rows[0]["n"]) if rows else 0

    def count(self, filter=None) -> int:
        return self._sync(self._count(dict_condition(filter)))

    async def acount(self, filter=None) -> int:
        return await self._async(self._count(dict_condition(filter)))

    # ------------------------------------------------------------------ removing

    async def _delete(self, ids, condition: Condition | None) -> int:
        where, variables = self._where(ids, condition)
        return len(_rows(await self._query(f"DELETE {self.table}{where} RETURN BEFORE", variables)))

    def delete(self, ids: Sequence[str] | None = None, filter=None) -> int:
        """Remove by id or metadata and return how many. With neither, nothing is removed: see :meth:`clear`."""
        condition = dict_condition(filter)
        if (ids is None and condition is None) or (ids is not None and not list(ids)):
            return 0
        return self._sync(self._delete(None if ids is None else list(ids), condition))

    async def adelete(self, ids: Sequence[str] | None = None, filter=None) -> int:
        condition = dict_condition(filter)
        if (ids is None and condition is None) or (ids is not None and not list(ids)):
            return 0
        return await self._async(self._delete(None if ids is None else list(ids), condition))

    async def _update(self, condition: Condition, assignments: dict[str, Any]) -> None:
        sets = ", ".join(f"{metadata_path(key)} = $u{index}" for index, key in enumerate(assignments))
        variables = {f"u{index}": value for index, value in enumerate(assignments.values())}
        await self._query(f"UPDATE {self.table} SET {sets} WHERE {condition.sql}", {**variables, **condition.vars})

    def clear(self) -> None:
        """Remove every document, keeping the table and its index."""
        self._sync(self._query(f"DELETE {self.table}"))

    async def aclear(self) -> None:
        await self._async(self._query(f"DELETE {self.table}"))

    async def _drop(self) -> None:
        if await self._table_info() is not None:
            await self._query(f"REMOVE TABLE {self.table}")
        self._ready = False
        self._dimensions = None

    def drop(self) -> None:
        """Remove the table with its documents and index."""
        self._sync(self._drop())

    async def adrop(self) -> None:
        await self._async(self._drop())


def _finite(vector: Sequence[float]) -> list[float]:
    values = [float(value) for value in vector]
    if not values or not all(isfinite(value) for value in values):
        raise ValueError("embedding values must be finite numbers")
    return values


def _rows(response: Any) -> list[dict[str, Any]]:
    if isinstance(response, dict):
        response = [response]
    return [row for row in response or [] if isinstance(row, dict)]


def _websocket_url(url: str) -> str:
    """``http://host:8000`` is accepted and becomes ``ws://host:8000/rpc/ws``."""
    if url.startswith(("http://", "https://")):
        url = "ws" + url[4:]
    scheme, _, rest = url.partition("://")
    return url if "/" in rest.rstrip("/") else f"{scheme}://{rest.rstrip('/')}/rpc/ws"
