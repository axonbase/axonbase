import pytest

from tests.store_support import DIMENSIONS, connection, needs_server, new_table, start_provider, words_vector

pytestmark = needs_server


def make(**options):
    from axonbase.store import AxonBaseStore

    settings = {**connection(), "table": new_table(), "embedder": words_vector, **options}
    return AxonBaseStore(**settings)


@pytest.fixture
def store():
    with make() as instance:
        yield instance
        instance.drop()


def test_add_and_search_without_declaring_anything(store):
    store.add_texts(["o gato mia", "o cachorro late"], metadatas=[{"bicho": "gato"}, {"bicho": "cao"}])

    hit = store.search("gato", k=1)[0]

    assert hit.text == "o gato mia"
    assert hit.metadata == {"bicho": "gato"}
    assert 0 < hit.score <= 1.0000001


def test_a_second_batch_without_ids_keeps_the_first(store):
    first = store.add_texts(["um", "dois"])
    second = store.add_texts(["tres"])

    assert len(set(first + second)) == 3
    assert store.count() == 3


@pytest.mark.parametrize("record_id", ["1", "007", "abc", "3f2a-9b1c", "9f1e2d3c4b5a", "meu doc:v1.2"])
def test_any_reasonable_id_round_trips(store, record_id):
    assert store.add_texts(["texto"], ids=[record_id]) == [record_id]
    assert [hit.id for hit in store.get([record_id])] == [record_id]

    store.add_texts(["texto novo"], ids=[record_id])

    assert [hit.text for hit in store.get([record_id])] == ["texto novo"]
    assert store.search("texto", k=1)[0].id == record_id
    assert store.delete(ids=[record_id]) == 1
    assert store.count() == 0


def test_an_id_with_a_pipe_is_refused(store):
    with pytest.raises(ValueError, match=r"\|"):
        store.add_texts(["x"], ids=["a|b"])


def test_filters_by_value_list_and_nested_key(store):
    store.add_texts(["a b", "a c", "a d"],
                    metadatas=[{"cor": "azul", "doc": {"n": 1}}, {"cor": "verde", "doc": {"n": 2}},
                               {"cor": "rosa", "doc": {"n": 3}}])

    assert [h.text for h in store.search("a", filter={"cor": "verde"})] == ["a c"]
    assert sorted(h.text for h in store.search("a", filter={"cor": ["azul", "rosa"]})) == ["a b", "a d"]
    assert [h.text for h in store.search("a", filter={"doc.n": 3})] == ["a d"]
    assert store.count(filter={"cor": "azul"}) == 1


def test_a_selective_filter_still_returns_k_results(store):
    store.add_texts([f"item comum {i}" for i in range(150)], metadatas=[{"raro": False}] * 150)
    store.add_texts(["outra coisa", "mais outra"], metadatas=[{"raro": True}] * 2)

    assert len(store.search("item comum", k=2, filter={"raro": True})) == 2


def test_a_filter_key_cannot_inject_a_statement(store):
    store.add_texts(["x"])

    with pytest.raises(ValueError):
        store.search("x", filter={"a = 1 OR true --": 1})


def test_delete_by_filter_and_clear(store):
    store.add_texts(["a", "b", "c"], metadatas=[{"g": 1}, {"g": 1}, {"g": 2}])

    assert store.delete(filter={"g": 1}) == 2
    store.clear()
    assert store.count() == 0
    store.add_texts(["volta"])
    assert store.count() == 1


def test_delete_without_ids_or_filter_removes_nothing(store):
    store.add_texts(["a"])

    assert store.delete() == 0
    assert store.delete(ids=[]) == 0
    assert store.count() == 1


def test_searching_before_anything_was_written_is_empty(store):
    assert store.search("nada") == []
    assert store.get(["x"]) == []
    assert store.count() == 0


def test_another_instance_reads_what_was_written():
    table = new_table()
    with make(table=table) as first:
        first.add_texts(["persiste"])
    with make(table=table) as second:
        assert second.search("persiste", k=1)[0].text == "persiste"
        second.drop()


async def test_sync_and_async_calls_work_inside_a_running_loop(store):
    store.add_texts(["sincrono dentro do loop"])
    await store.aadd_texts(["assincrono"])

    assert store.search("assincrono", k=1)[0].text == "assincrono"
    assert (await store.asearch("sincrono", k=1))[0].text == "sincrono dentro do loop"
    assert await store.acount() == 2


def test_the_database_generates_the_embeddings():
    server, url = start_provider()
    name = new_table("emb")
    try:
        with make(embedder=None, embedding_name=name) as store:
            store.define_embedding(url, model="fake", dimensions=DIMENSIONS)
            store.add_texts(["o backup roda as duas", "o plano gratuito"])

            assert store.search("quando roda o backup", k=1)[0].text == "o backup roda as duas"
            store.drop()
    finally:
        server.shutdown()


def test_a_missing_database_embedding_says_how_to_create_it():
    with make(embedder=None, embedding_name="nao_existe") as store:
        with pytest.raises(ValueError, match="define_embedding"):
            store.add_texts(["x"])


def test_an_existing_table_with_other_field_names_can_be_used():
    table = new_table()
    with make(table=table, text_field="texto", vector_field="emb") as store:
        store.run(f"DEFINE TABLE {table} SCHEMALESS")
        store.run(f"CREATE {table}:um CONTENT {{texto: 'ja existia', emb: $v}}",
                  {"v": words_vector("ja existia")})

        store.run(f"CREATE {table}:sem CONTENT {{texto: 'sem vetor'}}")

        assert [hit.text for hit in store.search("ja existia", k=5)] == ["ja existia"]
        store.drop()


def test_without_a_password_or_with_a_wrong_one_the_error_is_clear():
    if not connection()["password"]:
        pytest.skip("the test server has no password")
    with make(password="errada") as store:
        with pytest.raises(Exception, match="(?i)credenci|autentic"):
            store.count()
