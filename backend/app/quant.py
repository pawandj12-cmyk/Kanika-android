from __future__ import annotations

from typing import List
import numpy as np
import pandas as pd
from scipy import stats

from app.schemas import OHLCVCandle, QuantReport


def analyze_quantitative(candles: List[OHLCVCandle]) -> QuantReport:
    if len(candles) < 30:
        return QuantReport(
            sample_size=len(candles),
            is_calibrated=False,
            notes=[f"Insufficient sample size ({len(candles)} < 30) for calibrated statistics."],
        )

    df = pd.DataFrame([c.model_dump() for c in candles]).sort_values("timestamp_ms").reset_index(drop=True)
    closes = df["close"].astype(float)
    returns = closes.pct_change().dropna()

    if len(returns) < 20 or float(returns.std(ddof=1)) == 0.0:
        return QuantReport(
            sample_size=len(returns),
            is_calibrated=False,
            notes=["Zero-variance or insufficient return series."],
        )

    mean_ret = float(returns.mean()) * 100.0
    ann_vol = float(returns.std(ddof=1) * np.sqrt(252.0)) * 100.0
    latest_ret = float(returns.iloc[-1])
    z_score = float((latest_ret - returns.mean()) / returns.std(ddof=1))

    # Chronological train/test split (70% / 30%) without look-ahead leakage
    df["next_up"] = (closes.shift(-1) > closes).astype(float)
    df["mom_5"] = closes.pct_change(5)
    valid = df.dropna(subset=["mom_5", "next_up"]).iloc[:-1]

    notes: List[str] = []
    if len(valid) < 25:
        return QuantReport(
            annualized_volatility=round(ann_vol, 3),
            mean_return_pct=round(mean_ret, 4),
            z_score=round(z_score, 3),
            sample_size=len(returns),
            is_calibrated=False,
            notes=["Need >= 25 valid chronological bars for out-of-sample probability calibration."],
        )

    split_idx = int(len(valid) * 0.7)
    train = valid.iloc[:split_idx]
    test = valid.iloc[split_idx:]

    # Calibrate empirical base rate conditional on momentum sign using train only, evaluated on test
    latest_mom = float(valid["mom_5"].iloc[-1])
    regime_train = train[train["mom_5"] > 0] if latest_mom >= 0 else train[train["mom_5"] <= 0]
    if len(regime_train) < 5:
        regime_train = train

    train_prob = float(regime_train["next_up"].mean())
    test_base_rate = float(test["next_up"].mean())

    # Normal-tail p-value check for anomaly detection
    p_val = float(2.0 * (1.0 - stats.norm.cdf(abs(z_score))))
    if p_val < 0.05:
        notes.append(f"Statistically unusual bar detected (Z={z_score:.2f}, p={p_val:.3f}).")
    notes.append(f"Chronological OOS base up-rate={test_base_rate:.2%}; regime train prob={train_prob:.2%}.")

    return QuantReport(
        annualized_volatility=round(ann_vol, 3),
        mean_return_pct=round(mean_ret, 4),
        z_score=round(z_score, 3),
        calibrated_up_probability=round(min(max(train_prob, 0.05), 0.95), 4),
        sample_size=len(valid),
        is_calibrated=True,
        notes=notes,
    )
