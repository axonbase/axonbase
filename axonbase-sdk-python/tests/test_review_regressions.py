"""Failures found by review: each one lost data, leaked it or hung."""

import asyncio
import threading

import pytest

from tests.store_support import DIMENSIONS, connection, needs_server, new_table, start_provider, words_vector

pytestmark = needs_server


def make_store(**options):
    from axonbase.store import AxonBaseStore

    return AxonBaseStore(**{**connection(), "table": new_table(), "embedder": words_vector, **options})


@pytest.mark.parametrize("bad", [lambda text: [], lambda text: [float("nan")] * DIMENSIONS])
def test_a_bad_first_vector_does_not_damage_the_table(bad):
    table = new_table()
    with make_store(table=table, embedder=bad) as broken:
        with pytest.raises(ValueError):
            broken.add_texts(["x"])
    with make_store(table=table) as store:
        store.add_texts(["bom"])
        assert store.search("bom", k=1)[0].text == "bom"
        store.drop()


def test_vectors_of_different_sizes_in_one_batch_write_nothing():
    with make_store(embedder=lambda text: [1.0] * len(text)) as store:
        with pytest.raises(ValueError):
            store.add_texts(["ab", "abc"])
        assert store.count() == 0


@pytest.mark.parametrize("bad", [lambda text: [], lambda text: [1.0, 0.0, 0.0]])
def test_a_failing_upsert_keeps_what_was_stored(bad):
    pytest.importorskip("agno")
    from agno.knowledge.document import Document
    from axonbase.agno import AxonBaseVectorDb

    table = new_table("ag")
    good = AxonBaseVectorDb(**connection(), table=table, embedder=_agno_embedder(words_vector))
    good.upsert("h1", [Document(content="importante")])
    broken = AxonBaseVectorDb(**connection(), table=table, embedder=_agno_embedder(bad))

    with pytest.raises(ValueError):
        broken.upsert("h1", [Document(content="novo")])

    assert [d.content for d in good.search("importante")] == ["importante"]
    good.drop()


def test_upsert_removes_only_the_chunks_that_are_gone():
    pytest.importorskip("agno")
    from agno.knowledge.document import Document
    from axonbase.agno import AxonBaseVectorDb

    db = AxonBaseVectorDb(**connection(), table=new_table("ag"), embedder=_agno_embedder(words_vector))
    db.upsert("h", [Document(content="um"), Document(content="dois")])
    db.upsert("h", [Document(content="um"), Document(content="tres")])

    assert sorted(d.content for d in db.search("um dois tres", limit=10)) == ["tres", "um"]
    db.drop()


def test_documents_written_by_the_1_1_1_adapter_keep_their_owner():
    pytest.importorskip("agno")
    from agno.knowledge.document import Document
    from axonbase.agno import AxonBaseVectorDb

    db = AxonBaseVectorDb(**connection(), table=new_table("ag"), embedder=_agno_embedder(words_vector))
    db.store.add_texts(["segredo da ana"], [{"user_id": "ana"}], vectors=[words_vector("segredo da ana")],
                       extra=[{"content_hash": "h", "content_id": "c"}])

    assert db.search("segredo", user_id="bruno") == []
    assert [d.content for d in db.search("segredo", user_id="ana")] == ["segredo da ana"]
    assert not db.content_hash_exists("h") and db.content_hash_exists("h", user_id="ana")
    db.upsert("h", [Document(content="segredo novo")], user_id="ana")
    assert [d.content for d in db.search("segredo")] == ["segredo novo"]
    db.drop()


def test_a_table_dropped_by_another_instance_is_prepared_again():
    server, url = start_provider()
    name, table = new_table("emb"), new_table()
    try:
        with make_store(table=table, embedder=None, embedding_name=name) as first, \
                make_store(table=table, embedder=None, embedding_name=name) as second:
            first.define_embedding(url, model="fake", dimensions=DIMENSIONS)
            first.add_texts(["antes"])
            second.add_texts(["tambem antes"])
            first.drop()

            second.add_texts(["depois"])

            assert [hit.text for hit in second.search("depois", k=1)] == ["depois"]
            second.drop()
    finally:
        server.shutdown()


def test_close_while_another_thread_is_waiting_does_not_hang_it():
    entered = threading.Event()
    store = make_store()
    outcome = []

    async def slow():
        entered.set()
        await asyncio.sleep(60)

    def caller():
        try:
            store._sync(slow())
        except BaseException as error:  # noqa: BLE001
            outcome.append(type(error).__name__)

    thread = threading.Thread(target=caller, daemon=True)
    thread.start()
    assert entered.wait(5)
    store.close()
    thread.join(5)

    assert not thread.is_alive() and outcome


async def test_many_requests_after_a_lost_connection_reconnect_once():
    from axonbase import Axon

    axon = await Axon.connect(connection()["url"], reconnect_interval=0.05, timeout=10)
    if connection()["password"]:
        await axon.authenticate(await axon.signin("root", connection()["password"]))
    await axon.use("tests", "sdk")
    opened = []
    original = axon._open_ws

    async def counting(*args, **kwargs):
        opened.append(1)
        return await original(*args, **kwargs)

    axon._open_ws = counting
    await axon._ws.close()

    results = await asyncio.gather(*[axon.query("RETURN 1") for _ in range(16)])

    assert results == [1] * 16
    assert len(opened) == 1
    await axon.close()


def _agno_embedder(function):
    from agno.knowledge.embedder.base import Embedder

    class Sync(Embedder):
        def get_embedding(self, text):
            return function(text)

        def get_embedding_and_usage(self, text):
            return function(text), None

    return Sync()
