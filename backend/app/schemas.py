from __future__ import annotations

from enum import Enum
from typing import List, Optional
from pydantic import BaseModel, Field


class Exchange(str, Enum):
    NSE = "NSE"
    BSE = "BSE"


class Timeframe(str, Enum):
    M1 = "1m"
    M3 = "3m"
    M5 = "5m"
    M15 = "15m"
    M30 = "30m"
    H1 = "1h"
    D1 = "1D"


class DataStatus(str, Enum):
    LIVE = "LIVE"
    DELAYED = "DELAYED"
    STALE = "STALE"
    MISSING = "MISSING"
    DEMO = "DEMO"


class TrendBias(str, Enum):
    BULLISH = "BULLISH"
    BEARISH = "BEARISH"
    NEUTRAL = "NEUTRAL"


class TradeAction(str, Enum):
    BUY = "BUY"
    SELL = "SELL"
    WAIT = "WAIT"


class OHLCVCandle(BaseModel):
    timestamp_ms: int
    open: float = Field(..., gt=0)
    high: float = Field(..., gt=0)
    low: float = Field(..., gt=0)
    close: float = Field(..., gt=0)
    volume: int = Field(..., ge=0)


class DataIntegrityReport(BaseModel):
    is_valid: bool
    status: DataStatus
    delay_seconds: int = 0
    duplicate_count: int = 0
    missing_candle_count: int = 0
    anomalies: List[str] = Field(default_factory=list)


class LiveMarketPayload(BaseModel):
    symbol: str
    exchange: Exchange
    timeframe: Timeframe
    source: str
    timestamp_ms: int
    data_status: DataStatus
    delay_status: str
    current_price: float
    previous_close: float
    vwap: Optional[float] = None
    delivery_percent: Optional[float] = None
    pcr: Optional[float] = None
    india_vix: Optional[float] = None
    candles: List[OHLCVCandle]
    integrity: DataIntegrityReport


class TechnicalReport(BaseModel):
    timeframe: Timeframe
    rsi_14: Optional[float] = None
    macd_histogram: Optional[float] = None
    ema_9: Optional[float] = None
    ema_20: Optional[float] = None
    supertrend_bias: TrendBias = TrendBias.NEUTRAL
    adx_14: Optional[float] = None
    atr_14: Optional[float] = None
    support_levels: List[float] = Field(default_factory=list)
    resistance_levels: List[float] = Field(default_factory=list)
    bias: TrendBias = TrendBias.NEUTRAL
    trend_strength: int = Field(0, ge=0, le=100)


class SmartMoneyReport(BaseModel):
    market_structure: str = "Range"
    choch_detected: bool = False
    liquidity_sweep: Optional[str] = None
    unusual_volume_ratio: Optional[float] = None
    order_flow_bias: TrendBias = TrendBias.NEUTRAL
    note: str = "Algorithmic estimate from OHLCV; not exchange tick-level order book."


class FundamentalReport(BaseModel):
    pe_ratio: Optional[float] = None
    pb_ratio: Optional[float] = None
    roe_percent: Optional[float] = None
    debt_to_equity: Optional[float] = None
    revenue_growth_yoy: Optional[float] = None
    profit_growth_yoy: Optional[float] = None
    sector_trend: TrendBias = TrendBias.NEUTRAL
    strengths: List[str] = Field(default_factory=list)
    risks: List[str] = Field(default_factory=list)


class NewsItem(BaseModel):
    headline: str
    source: str
    published_at_iso: str
    sentiment: TrendBias
    impact_scope: str = "Company"


class QuantReport(BaseModel):
    annualized_volatility: Optional[float] = None
    mean_return_pct: Optional[float] = None
    z_score: Optional[float] = None
    calibrated_up_probability: Optional[float] = Field(None, ge=0.0, le=1.0)
    sample_size: int = 0
    is_calibrated: bool = False
    notes: List[str] = Field(default_factory=list)


class AiStructuredVerdict(BaseModel):
    provider_name: str
    available: bool
    market_trend: TrendBias = TrendBias.NEUTRAL
    technical_observations: List[str] = Field(default_factory=list)
    fundamental_observations: List[str] = Field(default_factory=list)
    important_news: List[str] = Field(default_factory=list)
    entry_zone: Optional[str] = None
    stop_loss: Optional[float] = None
    target_1: Optional[float] = None
    target_2: Optional[float] = None
    risks: List[str] = Field(default_factory=list)
    confidence_percent: int = Field(0, ge=0, le=100)
    reasons: List[str] = Field(default_factory=list)


class FinalDecisionReport(BaseModel):
    symbol: str
    exchange: Exchange
    timestamp_ms: int
    action: TradeAction
    current_price: float
    entry_price: Optional[float] = None
    stop_loss: Optional[float] = None
    target_1: Optional[float] = None
    target_2: Optional[float] = None
    risk_reward_ratio: Optional[float] = None
    position_size_qty: int = 0
    market_trend: TrendBias
    ai_consensus: str
    conflicting_evidence: List[str] = Field(default_factory=list)
    data_freshness: DataStatus
    confidence_level: int = Field(0, ge=0, le=100)
    reasons: List[str] = Field(default_factory=list)
