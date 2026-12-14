package org.kairosdb.metrics4j.internal;

import org.kairosdb.metrics4j.collectors.MetricCollector;
import org.kairosdb.metrics4j.reporting.MetricReporter;
import org.kairosdb.metrics4j.reporting.MetricValue;
import org.kairosdb.metrics4j.reporting.ReportedMetric;
import org.kairosdb.metrics4j.util.DurationParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public abstract class MetricsGatherer implements CollectorCollection
{
	private static final Logger log = LoggerFactory.getLogger(MetricsGatherer.class);
	public static final String COLLECTOR_REPORT_TTL = "collector-report-ttl";
	public static final Duration DEFAULT_COLLECTOR_REPORT_TTL = Duration.ofMinutes(10);

	private final Duration m_collectorReportTtl;

	protected MetricsGatherer(ArgKey argKey, Map<String, String> contextProperties)
	{
		m_collectorReportTtl = parseDuration(COLLECTOR_REPORT_TTL, contextProperties.get(COLLECTOR_REPORT_TTL),
				argKey, DEFAULT_COLLECTOR_REPORT_TTL);
	}

	/**
	 Parses a HOCON duration (ie 10m, 30s, 1h) from a context property.
	 See {@link DurationParser}
	 @param property Name of the property, used for logging
	 @param value Value of the property, may be null
	 @param argKey Source the property is for, used for logging
	 @param defaultValue Returned if value is null, invalid or not positive
	 @return Parsed duration or defaultValue
	 */
	protected static Duration parseDuration(String property, String value, ArgKey argKey, Duration defaultValue)
	{
		if (value == null)
			return defaultValue;

		Duration duration;
		try
		{
			duration = DurationParser.parse(value);
		}
		catch (IllegalArgumentException e)
		{
			log.error("Invalid {} value '{}' for {}, using default of {}", property, value, argKey,
					defaultValue == null ? "none" : defaultValue);
			return defaultValue;
		}

		//A zero or negative ttl would remove every collector on each report
		if (duration.isNegative() || duration.isZero())
		{
			log.error("Invalid {} value '{}' for {}, must be greater than zero, using default of {}",
					property, value, argKey, defaultValue == null ? "none" : defaultValue);
			return defaultValue;
		}

		return duration;
	}

	/**
	 A collector is only stale if it has neither reported nor been used within the ttl.
	 Checking last used protects collectors the application has just retrieved but
	 not yet put data into.
	 */
	private boolean isReportStale(AgedMetricCollector collector)
	{
		return collector.getLastReportedAge().compareTo(m_collectorReportTtl) > 0 &&
				collector.getLastUsedAge().compareTo(m_collectorReportTtl) > 0;
	}

	protected abstract ArgKey getArgKey();
	protected abstract Map<TagKey, AgedMetricCollector> getCollectors();

	@Override
	public Iterable<ReportedMetric> gatherMetrics(Instant now)
	{
		ArgKey argKey = getArgKey();
		Map<TagKey, AgedMetricCollector> collectors = getCollectors();

		List<ReportedMetric> ret = new ArrayList<>();
		List<TagKey> staleKeys = new ArrayList<>();
		for (Map.Entry<TagKey, AgedMetricCollector> entry : collectors.entrySet())
		{

			ReportedMetricImpl reportedMetric = new ReportedMetricImpl();
			reportedMetric.setTime(now)
					.setClassName(argKey.getClassName())
					.setSimpleClassName(argKey.getSimpleClassName())
					.setMethodName(argKey.getMethodName())
					.setTags(entry.getKey().getTags());

			MetricReporter reporter = new MetricReporter()
			{
				@Override
				public ReportedMetric.Sample put(String field, MetricValue value)
				{
					return reportedMetric.addSample(field, value);
				}

				@Override
				public void setContext(Map<String, String> context)
				{
					reportedMetric.setContext(context);
				}

			};

			AgedMetricCollector agedMetricCollector = entry.getValue();
			agedMetricCollector.getMetricCollector().reportMetric(reporter);

			if (reportedMetric.getSamples().size() == 0)
			{
				if (isReportStale(agedMetricCollector))
					staleKeys.add(entry.getKey());
			}
			else
			{
				agedMetricCollector.updateLastReported();
				ret.add(reportedMetric);
			}

		}

		for (TagKey staleKey : staleKeys)
		{
			//Recheck inside computeIfPresent so removal is atomic with getCollector, which
			//updates last used inside compute.  A collector retrieved since the check is kept.
			collectors.computeIfPresent(staleKey, (tk, collector) ->
			{
				if (isReportStale(collector))
				{
					log.debug("Removing collector for {} {} - tag key: {}", argKey.getClassName(), argKey.getMethodName(), tk);
					return null;  //returning null removes the entry
				}
				return collector;
			});
		}

		return ret;
	}

	protected static class AgedMetricCollector
	{
		private final MetricCollector m_metricCollector;
		private volatile long m_lastUsed;  //Timestamp of when the collector was accessed to put data into
		private volatile long m_lastReported;  //Timestamp of when the collector last reported a value - some collectors continue to report the same value

		public AgedMetricCollector(MetricCollector metricCollector)
		{
			m_metricCollector = metricCollector;
			m_lastUsed = m_lastReported = System.nanoTime();
		}

		public MetricCollector getMetricCollector()
		{
			return m_metricCollector;
		}

		public void updateLastUsed()
		{
			m_lastUsed = System.nanoTime();
		}

		public void updateLastReported()
		{
			m_lastReported = System.nanoTime();
		}

		public Duration getLastReportedAge()
		{
			return Duration.ofNanos(System.nanoTime() - m_lastReported);
		}

		public Duration getLastUsedAge()
		{
			return Duration.ofNanos(System.nanoTime() - m_lastUsed);
		}
	}

}
