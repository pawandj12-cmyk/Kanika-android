from __future__ import annotations

from typing import List

from app.schemas import (
    AiStructuredVerdict,
    DataStatus,
    FinalDecisionReport,
    LiveMarketPayload,
    QuantReport,
    TechnicalReport,
    TradeAction,
    TrendBias,
)


def evaluate_consensus(
    payload: LiveMarketPayload,
    technical: TechnicalReport,
    quant: QuantReport,
    ai_verdicts: List[AiStructuredVerdict],
    capital: float = 100000.0,
    risk_percent: float = 1.0,
) -> FinalDecisionReport:
    conflicts: List[str] = []
    reasons: List[str] = []

    if not payload.integrity.is_valid or payload.data_status in (DataStatus.STALE, DataStatus.MISSING):
        return FinalDecisionReport(
            symbol=payload.symbol,
            exchange=payload.exchange,
            timestamp_ms=payload.timestamp_ms,
            action=TradeAction.WAIT,
            current_price=payload.current_price,
            market_trend=TrendBias.NEUTRAL,
            ai_consensus="Disabled due to Data Integrity Gate",
            conflicting_evidence=payload.integrity.anomalies or ["Data is stale or incomplete."],
            data_freshness=payload.data_status,
            confidence_level=0,
            reasons=["WAIT enforced: essential market data is stale, missing, or invalid."],
        )

    available_verdicts = [v for v in ai_verdicts if v.available]
    bull_votes = sum(1 for v in available_verdicts if v.market_trend == TrendBias.BULLISH)
    bear_votes = sum(1 for v in available_verdicts if v.market_trend == TrendBias.BEARISH)

    if available_verdicts and bull_votes > 0 and bear_votes > 0:
        conflicts.append(f"AI disagreement: {bull_votes} Bullish vs {bear_votes} Bearish.")

    if technical.trend_strength < 35 or technical.bias == TrendBias.NEUTRAL:
        conflicts.append(f"Technical trend weak/neutral ({technical.bias.value}, strength {technical.trend_strength}%).")

    if payload.data_status == DataStatus.DEMO:
        conflicts.append("Simulated DEMO data active — not live exchange prices.")

    action = TradeAction.WAIT
    if technical.bias == TrendBias.BULLISH and technical.trend_strength >= 35:
        if not available_verdicts or bull_votes >= max(1, len(available_verdicts) // 2 + len(available_verdicts) % 2):
            if bear_votes == 0:
                action = TradeAction.BUY
    elif technical.bias == TrendBias.BEARISH and technical.trend_strength >= 35:
        if not available_verdicts or bear_votes >= max(1, len(available_verdicts) // 2 + len(available_verdicts) % 2):
            if bull_votes == 0:
                action = TradeAction.SELL

    price = payload.current_price
    atr = technical.atr_14 or (price * 0.008)
    sl_points = min(max(atr * 1.2, price * 0.004), price * 0.015)
    target_points = sl_points * 2.0

    if action == TradeAction.BUY:
        sl_price = round(price - sl_points, 2)
        t1_price = round(price + sl_points, 2)
        t2_price = round(price + target_points, 2)
    elif action == TradeAction.SELL:
        sl_price = round(price + sl_points, 2)
        t1_price = round(price - sl_points, 2)
        t2_price = round(price - target_points, 2)
    else:
        sl_price = None
        t1_price = None
        t2_price = None

    risk_amount = capital * (risk_percent / 100.0)
    qty = int(risk_amount // sl_points) if (action != TradeAction.WAIT and sl_points > 0) else 0

    avg_ai_conf = (
        sum(v.confidence_percent for v in available_verdicts) // len(available_verdicts)
        if available_verdicts
        else technical.trend_strength
    )
    if action == TradeAction.WAIT:
        conf_level = min(45, avg_ai_conf)
    else:
        conf_level = max(35, min(88, int((avg_ai_conf + technical.trend_strength) / 2)))

    if quant.is_calibrated and quant.calibrated_up_probability is not None:
        reasons.append(f"Quant calibrated up-prob: {quant.calibrated_up_probability:.1%} (n={quant.sample_size}).")
    reasons.append(f"Technical bias: {technical.bias.value} (strength {technical.trend_strength}%).")

    consensus_str = (
        f"{len(available_verdicts)} AI(s) active: Bullish={bull_votes}, Bearish={bear_votes}"
        if available_verdicts
        else "Quantitative & Technical consensus (no cloud AI verdicts supplied)"
    )

    return FinalDecisionReport(
        symbol=payload.symbol,
        exchange=payload.exchange,
        timestamp_ms=payload.timestamp_ms,
        action=action,
        current_price=price,
        entry_price=price if action != TradeAction.WAIT else None,
        stop_loss=sl_price,
        target_1=t1_price,
        target_2=t2_price,
        risk_reward_ratio=2.0 if action != TradeAction.WAIT else None,
        position_size_qty=qty,
        market_trend=technical.bias,
        ai_consensus=consensus_str,
        conflicting_evidence=conflicts,
        data_freshness=payload.data_status,
        confidence_level=conf_level,
        reasons=reasons,
    )
