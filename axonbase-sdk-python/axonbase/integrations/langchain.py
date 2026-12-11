"""The adapter name released up to 1.1.1. New code should import :mod:`axonbase.langchain`.

``AxonBaseLangChainVectorStore(vector_store, embeddings)`` keeps working with a client you connected, so only
its asynchronous methods are available.
"""

from typing import Any

from ..langchain import AxonBaseVectorStore as _VectorStore
from ..store import AxonBaseStore
from ..vectorstore import AxonBaseVectorStore


class AxonBaseLangChainVectorStore(_VectorStore):
    def __init__(self, store: AxonBaseVectorStore, embeddings: Any) -> None:
        backend = AxonBaseStore(client=store.axon, distance=store.distance, embedder=embeddings)
        # o nome já foi validado pela coleção, que aceita "." e "-"
        backend.table = store.collection
        super().__init__(embedding=embeddings, store=backend)
