package org.kairosdb.metrics4j.internal;

import org.junit.jupiter.api.Test;
import org.kairosdb.metrics4j.collectors.MetricCollector;
import org.kairosdb.metrics4j.reporting.LongValue;
import org.kairosdb.metrics4j.reporting.MetricReporter;

import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class MetricsGathererTest
{
	private class TestMetricsGatherer extends MetricsGatherer
	{
		private Map<TagKey, AgedMetricCollector> m_collectors = new HashMap<>();

		public TestMetricsGatherer()
		{
			this(Collections.emptyMap());
		}

		public TestMetricsGatherer(Map<String, String> contextProperties)
		{
			super(null, contextProperties);
		}

		public void addCollector(TagKey tagKey, AgedMetricCollector collector)
		{
			m_collectors.put(tagKey, collector);
		}

		@Override
		public MetricCollector getCollector(TagKey tagKey)
		{
			return null;
		}

		@Override
		protected ArgKey getArgKey()
		{
			return new ArgKey()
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
				public String getSimpleClassName() {
					return "TestClass";
				}
			};
		}

		@Override
		protected Map<TagKey, AgedMetricCollector> getCollectors()
		{
			return m_collectors;
		}
	}

	private class TestCollector implements MetricCollector
	{
		private final boolean m_report;

		public TestCollector(boolean report)
		{
			m_report = report;
		}

		@Override
		public void reportMetric(MetricReporter metricReporter)
		{
			if (m_report)
				metricReporter.put("myField", new LongValue(42));
		}

		@Override
		public void setContextProperties(Map<String, String> contextProperties)
		{

		}
	}

	private class FixedMetricCollector extends MetricsGatherer.AgedMetricCollector
	{
		private Duration m_age;

		public FixedMetricCollector(Duration age, MetricCollector metricCollector)
		{
			super(metricCollector);
			m_age = age;
		}

		@Override
		public Duration getLastReportedAge()
		{
			return m_age;
		}
	}


	@Test
	public void testAgedOutCollector()
	{
		TestMetricsGatherer tmg = new TestMetricsGatherer();

		MetricsGatherer.AgedMetricCollector metricCollector = mock(MetricsGatherer.AgedMetricCollector.class);
		when(metricCollector.getLastReportedAge()).thenReturn(Duration.ofMinutes(11));
		when(metricCollector.getLastUsedAge()).thenReturn(Duration.ofMinutes(11));
		when(metricCollector.getMetricCollector()).thenReturn(new TestCollector(false));

		tmg.addCollector(TagKey.newBuilder().addTag("tag1", "value1").build(),
				metricCollector);

		tmg.gatherMetrics(Instant.now());

		assertThat(tmg.getCollectors()).isEmpty();
		verify(metricCollector, never()).updateLastReported();
	}

	@Test
	public void testAgedOutCollector_reporting_but_aged()
	{
		TestMetricsGatherer tmg = new TestMetricsGatherer();
		MetricsGatherer.AgedMetricCollector metricCollector = mock(MetricsGatherer.AgedMetricCollector.class);
		when(metricCollector.getLastReportedAge()).thenReturn(Duration.ofMinutes(11));
		when(metricCollector.getLastUsedAge()).thenReturn(Duration.ofMinutes(11));
		when(metricCollector.getMetricCollector()).thenReturn(new TestCollector(true));

		tmg.addCollector(TagKey.newBuilder().addTag("tag1", "value1").build(),
				metricCollector);

		tmg.gatherMetrics(Instant.now());

		assertThat(tmg.getCollectors().size()).isEqualTo(1);
		verify(metricCollector).updateLastReported();
	}

	@Test
	public void testAgedOutCollector_not_reporting_not_aged()
	{
		TestMetricsGatherer tmg = new TestMetricsGatherer();
		MetricsGatherer.AgedMetricCollector metricCollector = mock(MetricsGatherer.AgedMetricCollector.class);
		when(metricCollector.getLastReportedAge()).thenReturn(Duration.ofMinutes(1));
		when(metricCollector.getLastUsedAge()).thenReturn(Duration.ofMinutes(1));
		when(metricCollector.getMetricCollector()).thenReturn(new TestCollector(false));

		tmg.addCollector(TagKey.newBuilder().addTag("tag1", "value1").build(),
				metricCollector);

		tmg.gatherMetrics(Instant.now());

		assertThat(tmg.getCollectors().size()).isEqualTo(1);
		verify(metricCollector, never()).updateLastReported();
	}

	private MetricsGatherer.AgedMetricCollector notReportingCollector(Duration lastReportedAge)
	{
		return notReportingCollector(lastReportedAge, lastReportedAge);
	}

	private MetricsGatherer.AgedMetricCollector notReportingCollector(Duration lastReportedAge, Duration lastUsedAge)
	{
		MetricsGatherer.AgedMetricCollector metricCollector = mock(MetricsGatherer.AgedMetricCollector.class);
		when(metricCollector.getLastReportedAge()).thenReturn(lastReportedAge);
		when(metricCollector.getLastUsedAge()).thenReturn(lastUsedAge);
		when(metricCollector.getMetricCollector()).thenReturn(new TestCollector(false));
		return metricCollector;
	}

	@Test
	public void testNotReportingButRecentlyUsed_kept()
	{
		//Application retrieved the collector but has not put data in it yet
		TestMetricsGatherer tmg = new TestMetricsGatherer();
		tmg.addCollector(TagKey.newBuilder().addTag("tag1", "value1").build(),
				notReportingCollector(Duration.ofMinutes(11), Duration.ofSeconds(1)));

		tmg.gatherMetrics(Instant.now());

		assertThat(tmg.getCollectors().size()).isEqualTo(1);
	}

	@Test
	public void testZeroReportTtl_usesDefault()
	{
		TestMetricsGatherer tmg = new TestMetricsGatherer(Collections.singletonMap(MetricsGatherer.COLLECTOR_REPORT_TTL, "0s"));
		tmg.addCollector(TagKey.newBuilder().addTag("tag1", "value1").build(),
				notReportingCollector(Duration.ofMinutes(9)));

		tmg.gatherMetrics(Instant.now());

		assertThat(tmg.getCollectors().size()).isEqualTo(1);
	}

	@Test
	public void testNegativeReportTtl_usesDefault()
	{
		TestMetricsGatherer tmg = new TestMetricsGatherer(Collections.singletonMap(MetricsGatherer.COLLECTOR_REPORT_TTL, "-5m"));
		tmg.addCollector(TagKey.newBuilder().addTag("tag1", "value1").build(),
				notReportingCollector(Duration.ofMinutes(9)));

		tmg.gatherMetrics(Instant.now());

		assertThat(tmg.getCollectors().size()).isEqualTo(1);
	}

	@Test
	public void testCustomReportTtl_removed()
	{
		TestMetricsGatherer tmg = new TestMetricsGatherer(Collections.singletonMap(MetricsGatherer.COLLECTOR_REPORT_TTL, "60s"));
		tmg.addCollector(TagKey.newBuilder().addTag("tag1", "value1").build(),
				notReportingCollector(Duration.ofMinutes(2)));

		tmg.gatherMetrics(Instant.now());

		assertThat(tmg.getCollectors()).isEmpty();
	}

	@Test
	public void testCustomReportTtl_kept()
	{
		TestMetricsGatherer tmg = new TestMetricsGatherer(Collections.singletonMap(MetricsGatherer.COLLECTOR_REPORT_TTL, "1 hour"));
		tmg.addCollector(TagKey.newBuilder().addTag("tag1", "value1").build(),
				notReportingCollector(Duration.ofMinutes(30)));

		tmg.gatherMetrics(Instant.now());

		assertThat(tmg.getCollectors().size()).isEqualTo(1);
	}

	@Test
	public void testInvalidReportTtl_usesDefault()
	{
		TestMetricsGatherer tmg = new TestMetricsGatherer(Collections.singletonMap(MetricsGatherer.COLLECTOR_REPORT_TTL, "ten minutes"));
		tmg.addCollector(TagKey.newBuilder().addTag("tag1", "value1").build(),
				notReportingCollector(Duration.ofMinutes(9)));
		tmg.addCollector(TagKey.newBuilder().addTag("tag1", "value2").build(),
				notReportingCollector(Duration.ofMinutes(11)));

		tmg.gatherMetrics(Instant.now());

		assertThat(tmg.getCollectors()).containsOnlyKeys(TagKey.newBuilder().addTag("tag1", "value1").build());
	}
}
