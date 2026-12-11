"""The adapter name released up to 1.1.1. New code should import :mod:`axonbase.agno`.

``AxonBaseAgnoVectorDb(vector_store, embedder)`` keeps working with a client you connected, so only its
asynchronous methods are available (use :class:`axonbase.agno.AxonBaseVectorDb` with ``Knowledge``).
"""

from typing import Any

from ..agno import AxonBaseVectorDb as _VectorDb
from ..store import AxonBaseStore
from ..vectorstore import AxonBaseVectorStore


class AxonBaseAgnoVectorDb(_VectorDb):
    def __init__(self, store: AxonBaseVectorStore, embedder: Any, **kwargs: Any) -> None:
        backend = AxonBaseStore(client=store.axon, distance=store.distance, embedder=embedder)
        # o nome já foi validado pela coleção, que aceita "." e "-"
        backend.table = store.collection
        super().__init__(embedder=embedder, store=backend, **kwargs)
