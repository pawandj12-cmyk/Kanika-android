from __future__ import annotations

from datetime import datetime, timezone, timedelta
from typing import List

from app.schemas import DataIntegrityReport, DataStatus, OHLCVCandle, Timeframe

IST_OFFSET = timedelta(hours=5, minutes=30)


def is_indian_market_open(timestamp_ms: int) -> bool:
    dt_utc = datetime.fromtimestamp(timestamp_ms / 1000.0, tz=timezone.utc)
    dt_ist = dt_utc + IST_OFFSET
    if dt_ist.weekday() >= 5:
        return False
    mins = dt_ist.hour * 60 + dt_ist.minute
    return (9 * 60 + 15) <= mins <= (15 * 60 + 30)


def validate_candles(
    candles: List[OHLCVCandle],
    timeframe: Timeframe,
    data_status: DataStatus,
    now_ms: int,
) -> DataIntegrityReport:
    anomalies: List[str] = []

    if data_status in (DataStatus.MISSING, DataStatus.STALE):
        anomalies.append(f"Feed reported status {data_status.value}.")

    if len(candles) < 20:
        anomalies.append(f"Insufficient candles ({len(candles)} < 20 minimum).")

    seen_ts = set()
    duplicate_count = 0
    invalid_ohlc = 0
    unordered = 0
    prev_ts = -1

    for c in candles:
        if c.timestamp_ms in seen_ts:
            duplicate_count += 1
        seen_ts.add(c.timestamp_ms)

        if c.timestamp_ms < prev_ts:
            unordered += 1
        prev_ts = c.timestamp_ms

        if c.high < max(c.open, c.close) or c.low > min(c.open, c.close) or c.high < c.low:
            invalid_ohlc += 1

    if duplicate_count > 0:
        anomalies.append(f"Detected {duplicate_count} duplicate candle timestamps.")
    if unordered > 0:
        anomalies.append(f"Detected {unordered} out-of-order candle timestamps.")
    if invalid_ohlc > 0:
        anomalies.append(f"Detected {invalid_ohlc} inconsistent OHLC bars.")

    latest_ts = candles[-1].timestamp_ms if candles else 0
    delay_seconds = max(0, int((now_ms - latest_ts) / 1000)) if latest_ts > 0 else 999999

    max_allowed_delay = 86400 if timeframe == Timeframe.D1 else 600
    if data_status == DataStatus.LIVE and delay_seconds > max_allowed_delay:
        anomalies.append(f"Live feed delayed by {delay_seconds}s (> {max_allowed_delay}s).")

    # Estimate missing bars for intraday series
    missing_count = 0
    tf_ms = {
        Timeframe.M1: 60_000,
        Timeframe.M3: 180_000,
        Timeframe.M5: 300_000,
        Timeframe.M15: 900_000,
        Timeframe.M30: 1_800_000,
        Timeframe.H1: 3_600_000,
        Timeframe.D1: 86_400_000,
    }[timeframe]
    if len(candles) >= 2 and timeframe != Timeframe.D1:
        for i in range(1, len(candles)):
            gap = candles[i].timestamp_ms - candles[i - 1].timestamp_ms
            if tf_ms < gap <= tf_ms * 4:
                missing_count += int(gap // tf_ms) - 1

    effective_status = data_status
    if data_status == DataStatus.LIVE and delay_seconds > max_allowed_delay:
        effective_status = DataStatus.STALE
    if len(candles) == 0:
        effective_status = DataStatus.MISSING

    is_valid = (
        effective_status in (DataStatus.LIVE, DataStatus.DELAYED, DataStatus.DEMO)
        and len(candles) >= 20
        and invalid_ohlc == 0
        and unordered == 0
    )

    return DataIntegrityReport(
        is_valid=is_valid,
        status=effective_status,
        delay_seconds=delay_seconds,
        duplicate_count=duplicate_count,
        missing_candle_count=missing_count,
        anomalies=anomalies,
    )
