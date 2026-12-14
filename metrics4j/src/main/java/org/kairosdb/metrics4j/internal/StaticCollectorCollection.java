package org.kairosdb.metrics4j.internal;

import org.kairosdb.metrics4j.collectors.MetricCollector;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/*
This class is used for adding sources via the MetricsSourceManager and not
dynamically using the interfaces.  The tags are defined in the addSource call.
 */
public class StaticCollectorCollection extends MetricsGatherer implements CollectorCollection
{
	private final Map<TagKey, AgedMetricCollector> m_collectors;
	private final ArgKey m_argKey;
	private final Map<String, String> m_contextProperties;

	public StaticCollectorCollection(ArgKey argKey, Map<String, String> contextProperties)
	{
		super(argKey, contextProperties);
		m_argKey = argKey;
		m_contextProperties = contextProperties;
		m_collectors = new ConcurrentHashMap<>();
	}

	/**
	 This method is only called by SourceInvocationHandler but it would never
	 call into a StaticCollectorCollection as they are not used for interface
	 invoked metrics.
	 @param tagKey TagKey for collector
	 @return MetricCollector
	 */
	@Override
	public MetricCollector getCollector(TagKey tagKey)
	{
		return m_collectors.get(tagKey).getMetricCollector();
	}

	public void removeCollector(TagKey tagKey)
	{
		m_collectors.remove(tagKey);
	}

	public void addCollector(TagKey tagKey, MetricCollector collector)
	{
		collector.setContextProperties(m_contextProperties);
		m_collectors.put(tagKey, new AgelessMetricCollector(collector));
	}

	@Override
	protected ArgKey getArgKey()
	{
		return m_argKey;
	}

	@Override
	protected Map<TagKey, AgedMetricCollector> getCollectors()
	{
		return m_collectors;
	}

	private class AgelessMetricCollector extends AgedMetricCollector
	{
		public AgelessMetricCollector(MetricCollector metricCollector)
		{
			super(metricCollector);
		}

		@Override
		public Duration getLastReportedAge()
		{
			return Duration.ZERO;
		}
	}
}
