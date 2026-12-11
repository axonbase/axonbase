import importlib
import sys

import pytest

from axonbase.vectorstore import VectorRecord


@pytest.mark.parametrize("module, extra", [("axonbase.langchain", "langchain_core"), ("axonbase.agno", "agno")])
def test_a_missing_library_says_which_extra_to_install(monkeypatch, module, extra):
    for name in [name for name in sys.modules if name == extra or name.startswith(extra + ".")] + [extra]:
        monkeypatch.setitem(sys.modules, name, None)
    monkeypatch.delitem(sys.modules, module, raising=False)

    with pytest.raises(ImportError, match=r"axonbase-sdk\["):
        importlib.import_module(module)


def test_numeric_vector_record_ids_are_valid():
    assert VectorRecord("0", "content", [1.0]).id == "0"
