package com.kaoflow.interfaces;

import com.kaoflow.model.Candle;
import com.kaoflow.model.Signal;

import java.util.List;
import java.util.Optional;

/**
 * Implemented by components that can analyze market data and generate signals.
 */
public interface Analyzable {

    /**
     * Analyze the given candle history and determine if a signal should be created.
     *
     * @param symbol  Trading pair symbol
     * @param candles Historical candle data (newest last)
     * @return Optional signal if conditions are met
     */
    Optional<Signal> analyze(String symbol, List<Candle> candles);

    /**
     * Human-readable name of this analysis strategy.
     */
    String getStrategyName();

    /**
     * Minimum number of candles required for this strategy.
     */
    int getMinimumCandlesRequired();
}
