# AxonBase Python SDK

Client for AxonBase, with a ready to use vector store for LangChain and Agno.

```bash
pip install 'axonbase-sdk[langchain]'   # or [agno]
```

The connection settings can come from the environment, so no example below needs to repeat them:

```bash
export AXON_URL=http://127.0.0.1:8000
export AXON_PASSWORD=your-root-password      # AXON_USER defaults to root
```

The table and the vector index are created on the first write. Every method has a synchronous form and an
asynchronous one.

## LangChain

```python
from langchain_openai import OpenAIEmbeddings
from axonbase.langchain import AxonBaseVectorStore

store = AxonBaseVectorStore.from_texts(
    ["The backup runs every day at 2 a.m. and is kept for 7 days."],
    OpenAIEmbeddings(model="text-embedding-3-small"),
    table="manual",
)

store.similarity_search("how long are the copies kept?", k=1)
retriever = store.as_retriever()            # use it in any chain
```

It is a standard `VectorStore`: `add_documents`, `similarity_search_with_score`,
`max_marginal_relevance_search`, `get_by_ids`, `delete`, and `filter={"area": "ops"}` on searches.

## Agno

```python
from agno.agent import Agent
from agno.knowledge.knowledge import Knowledge
from agno.knowledge.embedder.openai import OpenAIEmbedder
from agno.models.openai import OpenAIChat
from axonbase.agno import AxonBaseVectorDb

knowledge = Knowledge(vector_db=AxonBaseVectorDb(table="manual_agno", embedder=OpenAIEmbedder()))
knowledge.insert(name="backup", text_content="The backup runs every day at 2 a.m. and is kept for 7 days.")

agent = Agent(model=OpenAIChat(id="gpt-4o-mini"), knowledge=knowledge, search_knowledge=True)
agent.print_response("How long are the copies kept?")
```

## Let the database generate the embeddings

Leave the embedder out and AxonBase calls the provider itself, on writes and on searches. Define it once. The
API key is read from a variable of the **server** process (`docker run -e OPENAI_API_KEY ...`), never sent by
your application.

```python
from axonbase.store import AxonBaseStore

store = AxonBaseStore(table="manual_db")
store.define_embedding("https://api.openai.com/v1/embeddings",
                       model="text-embedding-3-small", dimensions=1536, key_env="OPENAI_API_KEY")

store.add_texts(["The backup runs every day at 2 a.m."], metadatas=[{"area": "ops"}])
store.search("when does the backup run?", filter={"area": "ops"})
```

The same applies to `AxonBaseVectorStore()` and `AxonBaseVectorDb()` built without an embedder.

## Filters

`filter={"area": "ops", "year": [2025, 2026]}` matches metadata by value, or by membership for a list. Agno
filter expressions (`EQ`, `IN`, `GT`, `CONTAINS`, `AND`, `OR`, `NOT`...) work too. A selective filter returns
every match only with an AxonBase server 1.1.2 or newer.

## A table you already have

```python
AxonBaseVectorStore(table="article", text_field="body", vector_field="emb", embedding=embeddings)
```

## Low level client

```python
from axonbase import Axon

axon = await Axon.connect("ws://127.0.0.1:8000/rpc/ws")
await axon.authenticate(await axon.signin("root", password))
await axon.use("app", "main")
await axon.query("SELECT * FROM person WHERE age > $min", {"min": 18})
```

`signin` returns the token; `authenticate` is what applies it to the connection.

## Upgrading from 1.1.1

`axonbase.integrations.langchain.AxonBaseLangChainVectorStore` and
`axonbase.integrations.agno.AxonBaseAgnoVectorDb` still accept a client you connected, asynchronously only.
Prefer the classes above. In 1.1.1 the LangChain adapter reused the ids `0`, `1`... on every batch without
ids, overwriting earlier documents; if you used it that way, load those documents again.
