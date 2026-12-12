import sys
import unittest
from pathlib import Path

BACKEND_ROOT = Path(__file__).resolve().parents[1]
if str(BACKEND_ROOT) not in sys.path:
    sys.path.insert(0, str(BACKEND_ROOT))

from fastapi.testclient import TestClient
from app.main import app
from app.schemas import DataStatus, Exchange, OHLCVCandle, Timeframe, TradeAction, TrendBias


def make_candles(n: int = 60, step: float = 1.5, start_ts: int = 1700000000000) -> list[dict]:
    out = []
    price = 100.0
    for i in range(n):
        o = price
        c = price + step
        h = max(o, c) + 0.5
        l = min(o, c) - 0.5
        out.append(
            {
                "timestamp_ms": start_ts + i * 900_000,
                "open": round(o, 2),
                "high": round(h, 2),
                "low": round(l, 2),
                "close": round(c, 2),
                "volume": 10000 + i * 100,
            }
        )
        price = c
    return out


class QuantAndIntegrityTests(unittest.TestCase):
    def setUp(self) -> None:
        self.client = TestClient(app)

    def test_integrity_catches_duplicates_and_stale_live(self) -> None:
        candles = make_candles(25, start_ts=1_000_000_000_000)
        candles.append(candles[-1])  # duplicate timestamp
        resp = self.client.post(
            "/api/v1/integrity/check",
            json={
                "timeframe": Timeframe.M15.value,
                "data_status": DataStatus.LIVE.value,
                "candles": candles,
                "now_ms": 1_000_500_000_000,
            },
        )
        self.assertEqual(resp.status_code, 200)
        data = resp.json()
        self.assertFalse(data["is_valid"])
        self.assertEqual(data["status"], DataStatus.STALE.value)
        self.assertEqual(data["duplicate_count"], 1)

    def test_quant_calibration_on_sufficient_series(self) -> None:
        candles = make_candles(60, step=0.8)
        resp = self.client.post("/api/v1/quant/analyze", json=candles)
        self.assertEqual(resp.status_code, 200)
        data = resp.json()
        self.assertTrue(data["is_calibrated"])
        self.assertIsNotNone(data["calibrated_up_probability"])
        self.assertGreaterEqual(data["sample_size"], 30)

    def test_decision_enforces_1_to_2_rr_on_valid_bullish_consensus(self) -> None:
        candles = make_candles(50, step=0.9)
        latest_ts = candles[-1]["timestamp_ms"]
        payload = {
            "symbol": "RELIANCE",
            "exchange": Exchange.NSE.value,
            "timeframe": Timeframe.M15.value,
            "source": "UpstoxAnalytics",
            "timestamp_ms": latest_ts,
            "data_status": DataStatus.LIVE.value,
            "delay_status": "Live",
            "current_price": candles[-1]["close"],
            "previous_close": candles[0]["close"],
            "candles": candles,
            "integrity": {"is_valid": True, "status": DataStatus.LIVE.value, "delay_seconds": 5},
        }
        technical = {
            "timeframe": Timeframe.M15.value,
            "rsi_14": 62.0,
            "atr_14": 1.2,
            "bias": TrendBias.BULLISH.value,
            "trend_strength": 70,
        }
        ai_verdicts = [
            {"provider_name": "ChatGPT", "available": True, "market_trend": TrendBias.BULLISH.value, "confidence_percent": 75},
            {"provider_name": "Gemini", "available": True, "market_trend": TrendBias.BULLISH.value, "confidence_percent": 72},
            {"provider_name": "Qwen", "available": True, "market_trend": TrendBias.BULLISH.value, "confidence_percent": 68},
        ]
        resp = self.client.post(
            "/api/v1/decision/evaluate",
            json={"payload": payload, "technical": technical, "ai_verdicts": ai_verdicts},
        )
        self.assertEqual(resp.status_code, 200)
        dec = resp.json()
        self.assertEqual(dec["action"], TradeAction.BUY.value)
        self.assertEqual(dec["risk_reward_ratio"], 2.0)
        self.assertGreater(dec["position_size_qty"], 0)


if __name__ == "__main__":
    unittest.main()
