package org.kairosdb.metrics4j.internal;

import org.kairosdb.metrics4j.collectors.Collector;
import org.kairosdb.metrics4j.collectors.MetricCollector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class CollectorCollectionAdapter extends MetricsGatherer implements CollectorCollection
{
	private static final Logger log = LoggerFactory.getLogger(CollectorCollectionAdapter.class);
	public static final String COLLECTOR_TTL_PROPERTY = "collector-ttl";

	private final Collector m_baseCollector;

	private final Map<TagKey, AgedMetricCollector> m_collectors;
	private final ArgKey m_argKey;
	private final Map<String, String> m_contextProperties;
	private final Duration m_collectorTtl;  //null means collectors never age out

	public CollectorCollectionAdapter(Collector baseCollector, ArgKey argKey,
			Map<String, String> contextProperties)
	{
		super(argKey, contextProperties);
		m_baseCollector = baseCollector;
		m_argKey = argKey;
		m_contextProperties = contextProperties;
		m_collectors = new ConcurrentHashMap<>();
		m_collectorTtl = parseDuration(COLLECTOR_TTL_PROPERTY, contextProperties.get(COLLECTOR_TTL_PROPERTY),
				argKey, null);
	}

	private AgedMetricCollector newCollector()
	{
		Collector clone = m_baseCollector.clone();
		clone.setContextProperties(m_contextProperties);
		return new AgedMetricCollector(clone);
	}

	void addCollector(TagKey tagKey, MetricCollector collector)
	{
		m_collectors.put(tagKey, new AgedMetricCollector(collector));
	}

	/**
	 Used by unit tests to control the age of a collector
	 */
	void addCollector(TagKey tagKey, AgedMetricCollector collector)
	{
		m_collectors.put(tagKey, collector);
	}

	@Override
	public MetricCollector getCollector(TagKey tagKey)
	{
		//compute so the lookup and the lastUsed update happen atomically with respect to removal in getCollectors
		AgedMetricCollector agedMetricCollector = m_collectors.compute(tagKey, (tk, existing) ->
		{
			AgedMetricCollector collector = (existing == null) ? newCollector() : existing;
			collector.updateLastUsed();
			return collector;
		});

		return agedMetricCollector.getMetricCollector();
	}

	@Override
	protected ArgKey getArgKey()
	{
		return m_argKey;
	}

	@Override
	protected Map<TagKey, AgedMetricCollector> getCollectors()
	{
		//Check if they have aged out.
		if (m_collectorTtl != null)
		{
			for (TagKey tagKey : m_collectors.keySet())
			{
				m_collectors.computeIfPresent(tagKey, (tk, collector) ->
				{
					if (collector.getLastUsedAge().compareTo(m_collectorTtl) > 0)
					{
						log.debug("Removing unused collector for {} - tag key: {}", m_argKey, tk);
						return null;  //returning null removes the entry
					}
					return collector;
				});
			}
		}

		return m_collectors;
	}
}
