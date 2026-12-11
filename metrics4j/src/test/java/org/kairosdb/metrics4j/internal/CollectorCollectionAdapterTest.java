package org.kairosdb.metrics4j.internal;

import org.junit.jupiter.api.Test;
import org.kairosdb.metrics4j.collectors.MetricCollector;
import org.kairosdb.metrics4j.collectors.impl.LongCounter;
import org.kairosdb.metrics4j.reporting.ReportedMetric;

import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.kairosdb.metrics4j.internal.CollectorCollectionAdapter.COLLECTOR_TTL_PROPERTY;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class CollectorCollectionAdapterTest
{
	private static final TagKey TAG_KEY = TagKey.newBuilder().addTag("tag1", "value1").build();

	private final ArgKey m_argKey = new ArgKey()
	{
		@Override
		public List<String> getConfigPath()
		{
			return Collections.emptyList();
		}

		@Override
		public String getMethodName()
		{
			return "testMethod";
		}

		@Override
		public String getClassName()
		{
			return "org.TestClass";
		}

		@Override
		public String getSimpleClassName()
		{
			return "TestClass";
		}
	};

	private CollectorCollectionAdapter createAdapter(Map<String, String> contextProperties)
	{
		//reportZero = true so the collector always reports, which is what used to keep it alive forever
		return new CollectorCollectionAdapter(new LongCounter(true, true), m_argKey, contextProperties);
	}

	private MetricsGatherer.AgedMetricCollector mockCollector(Duration lastUsedAge)
	{
		MetricsGatherer.AgedMetricCollector collector = mock(MetricsGatherer.AgedMetricCollector.class);
		when(collector.getLastUsedAge()).thenReturn(lastUsedAge);
		when(collector.getLastReportedAge()).thenReturn(Duration.ZERO);
		when(collector.getMetricCollector()).thenReturn(new LongCounter(true, true));
		return collector;
	}

	@Test
	public void testUnusedCollectorRemovedAfterTtl()
	{
		CollectorCollectionAdapter adapter = createAdapter(Collections.singletonMap(COLLECTOR_TTL_PROPERTY, "10m"));
		adapter.addCollector(TAG_KEY, mockCollector(Duration.ofMinutes(11)));

		Iterable<ReportedMetric> metrics = adapter.gatherMetrics(Instant.now());

		assertThat(metrics).isEmpty();
		assertThat(adapter.getCollectors()).isEmpty();
	}

	@Test
	public void testRecentlyUsedCollectorKept()
	{
		CollectorCollectionAdapter adapter = createAdapter(Collections.singletonMap(COLLECTOR_TTL_PROPERTY, "10 minutes"));
		adapter.addCollector(TAG_KEY, mockCollector(Duration.ofMinutes(1)));

		Iterable<ReportedMetric> metrics = adapter.gatherMetrics(Instant.now());

		assertThat(metrics).hasSize(1);
		assertThat(adapter.getCollectors()).containsOnlyKeys(TAG_KEY);
	}

	@Test
	public void testNoTtlCollectorKept()
	{
		CollectorCollectionAdapter adapter = createAdapter(Collections.emptyMap());
		adapter.addCollector(TAG_KEY, mockCollector(Duration.ofDays(1)));

		Iterable<ReportedMetric> metrics = adapter.gatherMetrics(Instant.now());

		assertThat(metrics).hasSize(1);
		assertThat(adapter.getCollectors()).containsOnlyKeys(TAG_KEY);
	}

	@Test
	public void testInvalidTtlCollectorKept()
	{
		CollectorCollectionAdapter adapter = createAdapter(Collections.singletonMap(COLLECTOR_TTL_PROPERTY, "ten minutes"));
		adapter.addCollector(TAG_KEY, mockCollector(Duration.ofDays(1)));

		Iterable<ReportedMetric> metrics = adapter.gatherMetrics(Instant.now());

		assertThat(metrics).hasSize(1);
		assertThat(adapter.getCollectors()).containsOnlyKeys(TAG_KEY);
	}

	@Test
	public void testNonPositiveTtlCollectorKept()
	{
		for (String ttl : new String[] {"0s", "-10m"})
		{
			CollectorCollectionAdapter adapter = createAdapter(Collections.singletonMap(COLLECTOR_TTL_PROPERTY, ttl));
			adapter.addCollector(TAG_KEY, mockCollector(Duration.ofMinutes(1)));

			Iterable<ReportedMetric> metrics = adapter.gatherMetrics(Instant.now());

			assertThat(metrics).hasSize(1);
			assertThat(adapter.getCollectors()).containsOnlyKeys(TAG_KEY);
		}
	}

	@Test
	public void testGetCollectorCreatesAndReusesCollector()
	{
		CollectorCollectionAdapter adapter = createAdapter(Collections.singletonMap(COLLECTOR_TTL_PROPERTY, "1h"));

		MetricCollector first = adapter.getCollector(TAG_KEY);
		MetricCollector second = adapter.getCollector(TAG_KEY);

		assertThat(first).isSameAs(second);
		assertThat(adapter.getCollectors()).containsOnlyKeys(TAG_KEY);
		assertThat(adapter.getCollectors().get(TAG_KEY).getLastUsedAge()).isLessThan(Duration.ofHours(1));
	}
}
