"""The LangChain adapter against a real server, including LangChain's own standard test suite."""

import pytest

pytest.importorskip("langchain_core")
pytest.importorskip("langchain_tests")

from langchain_core.documents import Document  # noqa: E402
from langchain_core.embeddings.fake import DeterministicFakeEmbedding  # noqa: E402
from langchain_tests.integration_tests.vectorstores import VectorStoreIntegrationTests  # noqa: E402

from tests.store_support import (  # noqa: E402
    DIMENSIONS, connection, needs_server, new_table, start_provider,
)

pytestmark = needs_server


class TestLangChainStandard(VectorStoreIntegrationTests):
    @pytest.fixture()
    def vectorstore(self):
        from axonbase.langchain import AxonBaseVectorStore

        store = AxonBaseVectorStore(**connection(), table=new_table("lc"), embedding=self.get_embeddings())
        try:
            yield store
        finally:
            store.store.drop()
            store.close()


@pytest.fixture
def store():
    from axonbase.langchain import AxonBaseVectorStore

    instance = AxonBaseVectorStore(
        **connection(), table=new_table("lc"), embedding=DeterministicFakeEmbedding(size=16))
    yield instance
    instance.store.drop()
    instance.close()


def test_from_texts_and_retriever():
    from axonbase.langchain import AxonBaseVectorStore

    store = AxonBaseVectorStore.from_texts(
        ["gato", "boi"], DeterministicFakeEmbedding(size=16), metadatas=[{"n": 1}, {"n": 2}],
        **connection(), table=new_table("lc"))

    found = store.as_retriever(search_kwargs={"k": 1}).invoke("boi")

    assert [d.page_content for d in found] == ["boi"]
    assert found[0].metadata == {"n": 2}
    store.store.drop()
    store.close()


async def test_afrom_documents_and_async_retriever():
    from axonbase.langchain import AxonBaseVectorStore

    store = await AxonBaseVectorStore.afrom_documents(
        [Document(page_content="gato", id="a")], DeterministicFakeEmbedding(size=16),
        **connection(), table=new_table("lc"))

    found = await store.as_retriever().ainvoke("gato")

    assert [d.id for d in found] == ["a"]
    await store.store.adrop()
    await store.aclose()


def test_filter_scores_and_threshold(store):
    store.add_texts(["gato", "boi"], metadatas=[{"tipo": "a"}, {"tipo": "b"}])

    assert [d.page_content for d in store.similarity_search("gato", filter={"tipo": "b"})] == ["boi"]
    document, distance = store.similarity_search_with_score("gato", k=1)[0]
    assert document.page_content == "gato" and distance == pytest.approx(0, abs=1e-6)
    document, relevance = store.similarity_search_with_relevance_scores("gato", k=1)[0]
    assert relevance == pytest.approx(1, abs=1e-6)
    retriever = store.as_retriever(search_type="similarity_score_threshold", search_kwargs={"score_threshold": 0.99})
    assert [d.page_content for d in retriever.invoke("gato")] == ["gato"]


def test_maximal_marginal_relevance_prefers_variety(store):
    store.add_texts(["gato", "gato", "boi"])

    found = store.max_marginal_relevance_search("gato", k=2, fetch_k=3, lambda_mult=0.1)

    assert sorted(d.page_content for d in found) == ["boi", "gato"]


async def test_async_maximal_marginal_relevance(store):
    await store.aadd_texts(["gato", "gato", "boi"])

    found = await store.as_retriever(search_type="mmr", search_kwargs={"k": 2, "lambda_mult": 0.1}).ainvoke("gato")

    assert sorted(d.page_content for d in found) == ["boi", "gato"]


def test_without_an_embedding_object_the_database_generates_the_vectors():
    from axonbase.langchain import AxonBaseVectorStore

    server, url = start_provider()
    name = new_table("emb")
    try:
        store = AxonBaseVectorStore(**connection(), table=new_table("lc"), embedding_name=name)
        store.store.define_embedding(url, model="fake", dimensions=DIMENSIONS)
        store.add_texts(["o backup roda as duas", "o plano gratuito"])

        assert store.similarity_search("quando roda o backup", k=1)[0].page_content == "o backup roda as duas"
        assert store.max_marginal_relevance_search("backup", k=1)[0].page_content == "o backup roda as duas"
        assert store.embeddings is None
        store.store.drop()
        store.close()
    finally:
        server.shutdown()


async def test_the_1_1_1_adapter_name_still_works_without_overwriting():
    from axonbase import Axon
    from axonbase.integrations.langchain import AxonBaseLangChainVectorStore
    from axonbase.vectorstore import AxonBaseVectorStore

    axon = await Axon.connect(connection()["url"])
    if connection()["password"]:
        await axon.authenticate(await axon.signin("root", connection()["password"]))
    await axon.use("tests", "sdk")
    old = AxonBaseVectorStore(axon, new_table("old"), dimensions=16)
    adapter = AxonBaseLangChainVectorStore(old, DeterministicFakeEmbedding(size=16))
    await adapter.aadd_documents([Document(page_content="gato"), Document(page_content="cao")])
    await adapter.aadd_documents([Document(page_content="boi")])

    assert await adapter.store.acount() == 3
    assert (await adapter.asimilarity_search("cao", k=1))[0].page_content == "cao"
    await adapter.store.adrop()
    await axon.close()
