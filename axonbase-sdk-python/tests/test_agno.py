"""The Agno adapter against a real server, driven by Agno's own ``Knowledge``."""

import pytest

pytest.importorskip("agno")

from agno.filters import AND, CONTAINS, EQ, GT, IN, NOT, OR, STARTSWITH  # noqa: E402
from agno.knowledge.document import Document  # noqa: E402
from agno.knowledge.embedder.base import Embedder  # noqa: E402
from agno.knowledge.knowledge import Knowledge  # noqa: E402

from tests.store_support import (  # noqa: E402
    DIMENSIONS, connection, needs_server, new_table, start_provider, words_vector,
)

pytestmark = needs_server


class WordsEmbedder(Embedder):
    dimensions = DIMENSIONS

    def get_embedding(self, text):
        return words_vector(text)

    def get_embedding_and_usage(self, text):
        return words_vector(text), None

    async def async_get_embedding(self, text):
        return words_vector(text)

    async def async_get_embedding_and_usage(self, text):
        return words_vector(text), None


def make(**options):
    from axonbase.agno import AxonBaseVectorDb

    return AxonBaseVectorDb(**{**connection(), "table": new_table("ag"), "embedder": WordsEmbedder(), **options})


@pytest.fixture
def db():
    instance = make()
    yield instance
    instance.drop()
    instance.store.close()


def contents(documents):
    return sorted(document.content for document in documents)


def test_knowledge_inserts_and_searches(db):
    knowledge = Knowledge(vector_db=db)

    knowledge.insert(name="backup", text_content="O backup roda todo dia as duas.", metadata={"area": "ops"})
    knowledge.insert(name="plano", text_content="O plano gratuito permite tres usuarios.")

    found = knowledge.search("quando roda o backup?", max_results=1)

    assert contents(found) == ["O backup roda todo dia as duas."]
    assert found[0].name == "backup"
    assert found[0].meta_data["area"] == "ops"


async def test_knowledge_inserts_and_searches_asynchronously(db):
    knowledge = Knowledge(vector_db=db)

    await knowledge.ainsert(name="backup", text_content="O backup roda todo dia as duas.")
    found = await knowledge.asearch("backup", max_results=1)

    assert contents(found) == ["O backup roda todo dia as duas."]


def test_inserting_the_same_content_again_does_not_duplicate(db):
    knowledge = Knowledge(vector_db=db)
    knowledge.insert(name="a", text_content="mesmo texto")
    knowledge.insert(name="a", text_content="mesmo texto")
    db.upsert("h", [Document(content="outro")])
    db.upsert("h", [Document(content="outro revisado")])

    assert db.get_count() == 2


def test_different_contents_never_overwrite_each_other(db):
    db.insert("h1", [Document(content="primeiro")])
    db.insert("h2", [Document(content="segundo")])
    db.insert("h3", [Document(id="x", content="terceiro"), Document(id="x", content="quarto")])

    assert db.get_count() == 4


def test_every_filter_expression(db):
    for text, tag, year in [("doc um", "alfa", 2023), ("doc dois", "beta", 2024), ("doc tres", "gama", 2025)]:
        db.insert(text, [Document(content=text, meta_data={"tag": tag, "year": year})])

    def search(filters):
        return contents(db.search("doc", limit=10, filters=filters))

    assert search({"tag": "beta"}) == ["doc dois"]
    assert search({"tag": ["alfa", "gama"]}) == ["doc tres", "doc um"]
    assert search([EQ("tag", "alfa")]) == ["doc um"]
    assert search([IN("year", [2024, 2025])]) == ["doc dois", "doc tres"]
    assert search([GT("year", 2024)]) == ["doc tres"]
    assert search([AND(GT("year", 2023), NOT(EQ("tag", "gama")))]) == ["doc dois"]
    assert search([OR(EQ("tag", "alfa"), EQ("tag", "gama"))]) == ["doc tres", "doc um"]
    assert search([CONTAINS("tag", "et")]) == ["doc dois"]
    assert search([STARTSWITH("tag", "al")]) == ["doc um"]


def test_each_user_sees_own_and_shared_documents(db):
    db.insert("h", [Document(content="compartilhado")])
    db.insert("h", [Document(content="da ana")], user_id="ana")
    db.insert("h", [Document(content="do bruno")], user_id="bruno")

    assert contents(db.search("compartilhado ana bruno", limit=10, user_id="ana")) == ["compartilhado", "da ana"]
    assert len(db.search("compartilhado ana bruno", limit=10)) == 3
    assert db.content_hash_exists("h", user_id="ana") and db.content_hash_exists("h")
    db.upsert("h", [Document(content="da ana nova")], user_id="ana")
    assert contents(db.search("ana bruno compartilhado", limit=10)) == ["compartilhado", "da ana nova", "do bruno"]


def test_removal_by_content_name_id_and_metadata(db):
    db.insert("h1", [Document(content="um", name="n1", content_id="c1")])
    db.insert("h2", [Document(content="dois", name="n2", content_id="c2", meta_data={"k": 1})])
    db.insert("h3", [Document(content="tres", name="n3", content_id="c3")])
    db.update_metadata("c3", {"novo": "sim"})
    assert contents(db.search("tres", limit=10, filters={"novo": "sim"})) == ["tres"]

    assert db.name_exists("n1") and db.delete_by_content_id("c1") and not db.name_exists("n1")
    assert db.delete_by_metadata({"k": 1})
    document_id = db.search("tres", limit=1)[0].id
    assert db.id_exists(document_id) and db.delete_by_id(document_id)
    assert not db.delete_by_name("n3")
    assert db.get_count() == 0


async def test_async_variants_and_drop():
    db = make()
    assert not await db.async_exists()
    await db.async_create()
    assert await db.async_exists()
    await db.async_upsert("h", [Document(content="assincrono", name="a")])

    assert contents(await db.async_search("assincrono")) == ["assincrono"]
    assert await db.async_name_exists("a")
    await db.async_drop()
    assert not await db.async_exists()
    db.store.close()


def test_similarity_threshold_drops_far_documents():
    db = make(similarity_threshold=0.9)
    db.insert("h", [Document(content="gato"), Document(content="assunto totalmente diferente")])

    assert contents(db.search("gato", limit=10)) == ["gato"]
    db.drop()
    db.store.close()


def test_without_an_embedder_the_database_generates_the_vectors():
    server, url = start_provider()
    name = new_table("emb")
    try:
        db = make(embedder=None, embedding_name=name)
        db.store.define_embedding(url, model="fake", dimensions=DIMENSIONS)
        knowledge = Knowledge(vector_db=db)
        knowledge.insert(name="backup", text_content="o backup roda as duas")
        knowledge.insert(name="plano", text_content="o plano gratuito")

        assert contents(knowledge.search("backup", max_results=1)) == ["o backup roda as duas"]
        db.drop()
        db.store.close()
    finally:
        server.shutdown()


async def test_the_1_1_1_adapter_name_still_works_with_a_connected_client():
    from axonbase import Axon
    from axonbase.integrations.agno import AxonBaseAgnoVectorDb
    from axonbase.vectorstore import AxonBaseVectorStore

    axon = await Axon.connect(connection()["url"])
    if connection()["password"]:
        await axon.authenticate(await axon.signin("root", connection()["password"]))
    await axon.use("tests", "sdk")
    db = AxonBaseAgnoVectorDb(AxonBaseVectorStore(axon, new_table("old"), dimensions=DIMENSIONS), WordsEmbedder())
    await db.async_create()
    await db.async_insert("h1", [Document(content="gato")])
    await db.async_insert("h2", [Document(content="boi")])

    assert contents(await db.async_search("boi", limit=1)) == ["boi"]
    assert await db.store.acount() == 2
    await db.async_drop()
    await axon.close()
