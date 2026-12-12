import os

from fastapi import FastAPI, Header, HTTPException

from common import identifier, sql

app = FastAPI(title="stock-service")
ORCHESTRATOR = os.getenv("ORCHESTRATOR_URL", "http://127.0.0.1:8000")
STOCK_DB = os.getenv("STOCK_DB_URL", "http://127.0.0.1:8013")


@app.post("/reservations")
def reserve_stock(order_id: str, fail_at: str | None = None, x_correlation_id: str = Header()):
    order_id = identifier(order_id)
    x_correlation_id = identifier(x_correlation_id)
    try:
        sql(STOCK_DB, f"CREATE stock_reservation:{order_id} CONTENT {{order_id: '{order_id}', status: 'RESERVED'}}", "stock", x_correlation_id)
        sql(STOCK_DB, "UPDATE stock:main SET quantity = quantity - 1", "stock", x_correlation_id)
        if fail_at == "stock":
            raise RuntimeError("simulated stock failure")
        sql(ORCHESTRATOR, f"COMMIT SAGA pedido WITH CORRELATION '{x_correlation_id}'", "orchestrator", x_correlation_id)
        return {"order_id": order_id, "status": "RESERVED"}
    except Exception as error:
        raise HTTPException(status_code=409, detail=str(error)) from error
