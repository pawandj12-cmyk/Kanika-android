import sys
import unittest
from pathlib import Path

BACKEND_ROOT = Path(__file__).resolve().parents[1]
if str(BACKEND_ROOT) not in sys.path:
    sys.path.insert(0, str(BACKEND_ROOT))

from fastapi.testclient import TestClient
from app.main import app
from app.schemas import (
    DataIntegrityReport,
    DataStatus,
    Exchange,
    FinalDecisionReport,
    LiveMarketPayload,
    OHLCVCandle,
    Timeframe,
    TradeAction,
    TrendBias,
)


class Phase1SchemaAndHealthTests(unittest.TestCase):
    def setUp(self) -> None:
        self.client = TestClient(app)

    def test_health_endpoint(self) -> None:
        resp = self.client.get("/health")
        self.assertEqual(resp.status_code, 200)
        body = resp.json()
        self.assertEqual(body["status"], "ok")
        self.assertEqual(len(body["engines"]), 5)

    def test_schema_info_endpoint(self) -> None:
        resp = self.client.get("/api/v1/schema-info")
        self.assertEqual(resp.status_code, 200)
        self.assertEqual(resp.json()["decision_schema"], "FinalDecisionReport")

    def test_live_payload_and_final_decision_wait_on_stale_data(self) -> None:
        payload = LiveMarketPayload(
            symbol="NIFTY 50",
            exchange=Exchange.NSE,
            timeframe=Timeframe.M15,
            source="TestFeed",
            timestamp_ms=1700000000000,
            data_status=DataStatus.STALE,
            delay_status="Delayed > 15m",
            current_price=24500.0,
            previous_close=24450.0,
            candles=[
                OHLCVCandle(
                    timestamp_ms=1700000000000,
                    open=24480.0,
                    high=24510.0,
                    low=24470.0,
                    close=24500.0,
                    volume=120000,
                )
            ],
            integrity=DataIntegrityReport(
                is_valid=False,
                status=DataStatus.STALE,
                delay_seconds=900,
                anomalies=["Stale market feed"],
            ),
        )
        self.assertFalse(payload.integrity.is_valid)

        decision = FinalDecisionReport(
            symbol=payload.symbol,
            exchange=payload.exchange,
            timestamp_ms=payload.timestamp_ms,
            action=TradeAction.WAIT,
            current_price=payload.current_price,
            market_trend=TrendBias.NEUTRAL,
            ai_consensus="Disabled due to stale data",
            conflicting_evidence=["Stale feed detected"],
            data_freshness=payload.data_status,
            confidence_level=0,
            reasons=["WAIT enforced by Data Integrity Gate"],
        )
        self.assertEqual(decision.action, TradeAction.WAIT)

    def test_backend_api_key_auth_enforcement(self):
        import os
        os.environ["KANIKA_BACKEND_API_KEY"] = "secret-test-key"
        try:
            r_unauth = self.client.get("/api/v1/schema-info")
            self.assertEqual(r_unauth.status_code, 401)
            r_auth = self.client.get("/api/v1/schema-info", headers={"X-Kanika-Backend-Key": "secret-test-key"})
            self.assertEqual(r_auth.status_code, 200)
        finally:
            os.environ.pop("KANIKA_BACKEND_API_KEY", None)


if __name__ == "__main__":
    unittest.main()
