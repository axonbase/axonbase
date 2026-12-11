"""AxonBase as a LangChain vector store.

    from axonbase.langchain import AxonBaseVectorStore

    store = AxonBaseVectorStore.from_texts(texts, OpenAIEmbeddings(), password="...")
    retriever = store.as_retriever()

Without an ``embedding`` object the database generates the vectors (``DEFINE EMBEDDING``).
Requires ``pip install 'axonbase-sdk[langchain]'``.
"""

from typing import Any, Iterable, Sequence

try:
    from langchain_core.documents import Document
    from langchain_core.embeddings import Embeddings
    from langchain_core.vectorstores import VectorStore
except ImportError as error:  # pragma: no cover - depends on the environment
    raise ImportError("LangChain support requires: pip install 'axonbase-sdk[langchain]'") from error

from .store import AxonBaseStore, Hit

__all__ = ["AxonBaseVectorStore"]


class AxonBaseVectorStore(VectorStore):
    """LangChain ``VectorStore`` over one AxonBase table, synchronous and asynchronous.

    Accepts every option of :class:`axonbase.store.AxonBaseStore` (``url``, ``password``, ``table``,
    ``namespace``, ``database``, ``text_field``, ``vector_field``, ``distance``...), or a ``store`` already built.
    """

    def __init__(
        self,
        url: str | None = None,
        *,
        embedding: Embeddings | None = None,
        store: AxonBaseStore | None = None,
        **options: Any,
    ) -> None:
        self.store = store or AxonBaseStore(url, embedder=embedding, **options)
        self._embedding = embedding

    @property
    def embeddings(self) -> Embeddings | None:
        return self._embedding

    def close(self) -> None:
        self.store.close()

    async def aclose(self) -> None:
        await self.store.aclose()

    # ------------------------------------------------------------------ writing

    def add_texts(self, texts: Iterable[str], metadatas: list[dict] | None = None, *,
                  ids: list[str] | None = None, **kwargs: Any) -> list[str]:
        return self.store.add_texts(list(texts), metadatas, ids)

    async def aadd_texts(self, texts: Iterable[str], metadatas: list[dict] | None = None, *,
                         ids: list[str] | None = None, **kwargs: Any) -> list[str]:
        return await self.store.aadd_texts(list(texts), metadatas, ids)

    @classmethod
    def from_texts(cls, texts: list[str], embedding: Embeddings | None = None,
                   metadatas: list[dict] | None = None, *, ids: list[str] | None = None,
                   **options: Any) -> "AxonBaseVectorStore":
        instance = cls(embedding=embedding, **options)
        instance.add_texts(texts, metadatas, ids=ids)
        return instance

    @classmethod
    async def afrom_texts(cls, texts: list[str], embedding: Embeddings | None = None,
                          metadatas: list[dict] | None = None, *, ids: list[str] | None = None,
                          **options: Any) -> "AxonBaseVectorStore":
        instance = cls(embedding=embedding, **options)
        await instance.aadd_texts(texts, metadatas, ids=ids)
        return instance

    def delete(self, ids: list[str] | None = None, **kwargs: Any) -> bool:
        self.store.delete(ids, kwargs.get("filter"))
        return True

    async def adelete(self, ids: list[str] | None = None, **kwargs: Any) -> bool:
        await self.store.adelete(ids, kwargs.get("filter"))
        return True

    # ------------------------------------------------------------------ reading

    def get_by_ids(self, ids: Sequence[str], /) -> list[Document]:
        return [_document(hit) for hit in self.store.get(ids)]

    async def aget_by_ids(self, ids: Sequence[str], /) -> list[Document]:
        return [_document(hit) for hit in await self.store.aget(ids)]

    def similarity_search(self, query: str, k: int = 4, filter: dict | None = None,
                          **kwargs: Any) -> list[Document]:
        return [_document(hit) for hit in self.store.search(query, k, filter)]

    async def asimilarity_search(self, query: str, k: int = 4, filter: dict | None = None,
                                 **kwargs: Any) -> list[Document]:
        return [_document(hit) for hit in await self.store.asearch(query, k, filter)]

    def similarity_search_with_score(self, query: str, k: int = 4, filter: dict | None = None,
                                     **kwargs: Any) -> list[tuple[Document, float]]:
        """The score is the distance: smaller is closer."""
        return [(_document(hit), hit.distance) for hit in self.store.search(query, k, filter)]

    async def asimilarity_search_with_score(self, query: str, k: int = 4, filter: dict | None = None,
                                            **kwargs: Any) -> list[tuple[Document, float]]:
        return [(_document(hit), hit.distance) for hit in await self.store.asearch(query, k, filter)]

    def similarity_search_by_vector(self, embedding: list[float], k: int = 4, filter: dict | None = None,
                                    **kwargs: Any) -> list[Document]:
        return [_document(hit) for hit in self.store.search_by_vector(embedding, k, filter)]

    async def asimilarity_search_by_vector(self, embedding: list[float], k: int = 4, filter: dict | None = None,
                                           **kwargs: Any) -> list[Document]:
        return [_document(hit) for hit in await self.store.asearch_by_vector(embedding, k, filter)]

    def _select_relevance_score_fn(self):
        if self.store.distance == "cosine":
            return lambda distance: 1.0 - distance
        return lambda distance: 1.0 / (1.0 + distance)

    # ------------------------------------------------------------------ maximal marginal relevance

    def max_marginal_relevance_search(self, query: str, k: int = 4, fetch_k: int = 20,
                                      lambda_mult: float = 0.5, filter: dict | None = None,
                                      **kwargs: Any) -> list[Document]:
        if not self.store.exists():
            return []
        return self.max_marginal_relevance_search_by_vector(
            self.store.embed_query(query), k, fetch_k, lambda_mult, filter)

    async def amax_marginal_relevance_search(self, query: str, k: int = 4, fetch_k: int = 20,
                                             lambda_mult: float = 0.5, filter: dict | None = None,
                                             **kwargs: Any) -> list[Document]:
        if not await self.store.aexists():
            return []
        return await self.amax_marginal_relevance_search_by_vector(
            await self.store.aembed_query(query), k, fetch_k, lambda_mult, filter)

    def max_marginal_relevance_search_by_vector(self, embedding: list[float], k: int = 4, fetch_k: int = 20,
                                                lambda_mult: float = 0.5, filter: dict | None = None,
                                                **kwargs: Any) -> list[Document]:
        hits = self.store.search_by_vector(embedding, max(fetch_k, k), filter, with_vector=True)
        return [_document(hit) for hit in _diverse(hits, k, lambda_mult)]

    async def amax_marginal_relevance_search_by_vector(self, embedding: list[float], k: int = 4, fetch_k: int = 20,
                                                       lambda_mult: float = 0.5, filter: dict | None = None,
                                                       **kwargs: Any) -> list[Document]:
        hits = await self.store.asearch_by_vector(embedding, max(fetch_k, k), filter, with_vector=True)
        return [_document(hit) for hit in _diverse(hits, k, lambda_mult)]


def _document(hit: Hit) -> Document:
    return Document(id=hit.id, page_content=hit.text, metadata=hit.metadata)


def _cosine(a: list[float], b: list[float]) -> float:
    norm = (sum(x * x for x in a) * sum(y * y for y in b)) ** 0.5
    return sum(x * y for x, y in zip(a, b)) / norm if norm else 0.0


def _diverse(hits: list[Hit], k: int, lambda_mult: float) -> list[Hit]:
    """Maximal marginal relevance: close to the query, far from what was already chosen."""
    chosen: list[Hit] = []
    remaining = list(hits)
    while remaining and len(chosen) < k:
        best = max(remaining, key=lambda hit: lambda_mult * hit.score - (1 - lambda_mult) * max(
            (_cosine(hit.vector, other.vector) for other in chosen), default=0.0))
        chosen.append(best)
        remaining.remove(best)
    return chosen
