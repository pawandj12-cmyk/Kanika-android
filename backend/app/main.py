from __future__ import annotations

import os
import time
from typing import List, Optional
from fastapi import Depends, FastAPI, Header, HTTPException
from pydantic import BaseModel, Field

from app.consensus import evaluate_consensus
from app.integrity import validate_candles
from app.quant import analyze_quantitative
from app.schemas import (
    AiStructuredVerdict,
    DataIntegrityReport,
    DataStatus,
    FinalDecisionReport,
    LiveMarketPayload,
    OHLCVCandle,
    QuantReport,
    TechnicalReport,
    Timeframe,
)

app = FastAPI(
    title="KANIKA — Quantitative & Research Engine",
    version="1.2.0",
    description="Modular 5-engine research, verification, and quantitative intelligence API for KANIKA.",
)


def verify_backend_key(
    x_kanika_backend_key: Optional[str] = Header(default=None),
    x_pawan_backend_key: Optional[str] = Header(default=None),
) -> None:
    expected = (os.getenv("KANIKA_BACKEND_API_KEY") or os.getenv("PAWAN_BACKEND_API_KEY", "")).strip()
    provided = x_kanika_backend_key or x_pawan_backend_key
    if expected and provided != expected:
        raise HTTPException(status_code=401, detail="Invalid or missing X-Kanika-Backend-Key")


class IntegrityCheckRequest(BaseModel):
    timeframe: Timeframe
    data_status: DataStatus
    candles: List[OHLCVCandle]
    now_ms: int = Field(default_factory=lambda: int(time.time() * 1000))


class DecisionEvaluateRequest(BaseModel):
    payload: LiveMarketPayload
    technical: TechnicalReport
    ai_verdicts: List[AiStructuredVerdict] = Field(default_factory=list)
    capital: float = 100000.0
    risk_percent: float = 1.0


@app.get("/health")
def health_check() -> dict:
    return {
        "status": "ok",
        "service": "kanika-backend",
        "version": "1.2.0",
        "auth_enabled": bool((os.getenv("KANIKA_BACKEND_API_KEY") or os.getenv("PAWAN_BACKEND_API_KEY", "")).strip()),
        "engines": [
            "live_data_integrity",
            "technical_and_analysis",
            "multi_ai",
            "quantitative",
            "consensus_decision",
        ],
    }


@app.get("/api/v1/schema-info", dependencies=[Depends(verify_backend_key)])
def schema_info() -> dict:
    return {
        "decision_schema": FinalDecisionReport.model_json_schema()["title"],
        "priority_order": "DATA ACCURACY > DATA VERIFICATION > ANALYSIS QUALITY > RISK MANAGEMENT > AI CONSENSUS > UX",
    }


@app.post("/api/v1/integrity/check", response_model=DataIntegrityReport, dependencies=[Depends(verify_backend_key)])
def check_data_integrity(req: IntegrityCheckRequest) -> DataIntegrityReport:
    return validate_candles(req.candles, req.timeframe, req.data_status, req.now_ms)


@app.post("/api/v1/quant/analyze", response_model=QuantReport, dependencies=[Depends(verify_backend_key)])
def run_quant_analysis(candles: List[OHLCVCandle]) -> QuantReport:
    return analyze_quantitative(candles)


@app.post("/api/v1/decision/evaluate", response_model=FinalDecisionReport, dependencies=[Depends(verify_backend_key)])
def run_decision_evaluation(req: DecisionEvaluateRequest) -> FinalDecisionReport:
    quant = analyze_quantitative(req.payload.candles)
    return evaluate_consensus(
        payload=req.payload,
        technical=req.technical,
        quant=quant,
        ai_verdicts=req.ai_verdicts,
        capital=req.capital,
        risk_percent=req.risk_percent,
    )
