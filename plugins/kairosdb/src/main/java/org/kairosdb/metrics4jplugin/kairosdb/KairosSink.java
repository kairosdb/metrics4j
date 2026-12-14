package org.kairosdb.metrics4jplugin.kairosdb;

import lombok.Getter;
import lombok.Setter;
import org.kairosdb.client.Client;
import org.kairosdb.client.HttpClient;
import org.kairosdb.client.TelnetClient;
import org.kairosdb.client.builder.Metric;
import org.kairosdb.client.builder.MetricBuilder;
import org.kairosdb.metrics4j.MetricsContext;
import org.kairosdb.metrics4j.formatters.DefaultFormatter;
import org.kairosdb.metrics4j.formatters.Formatter;
import org.kairosdb.metrics4j.internal.FormattedMetric;
import org.kairosdb.metrics4j.reporting.DoubleValue;
import org.kairosdb.metrics4j.reporting.LongValue;
import org.kairosdb.metrics4j.reporting.MetricValue;
import org.kairosdb.metrics4j.reporting.StringValue;
import org.kairosdb.metrics4j.sinks.MetricSink;
import org.kairosdb.metrics4j.util.DurationParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.Closeable;
import java.io.IOException;
import java.net.MalformedURLException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

public class KairosSink implements MetricSink, Closeable
{
	private Logger logger = LoggerFactory.getLogger(KairosSink.class);
	private static final Formatter DEFAULT_FORMATTER = new DefaultFormatter();
	private static final String TTL_PROPERTY = "ttl";
	private static final Pattern PLAIN_NUMBER = Pattern.compile("\\d+");
	private static final long INVALID_TTL = -1;
	private Client m_client;
	private final Map<String, Long> m_ttlCache = new ConcurrentHashMap<>();

	@Setter
	private String hostUrl = "http://localhost";

	@Setter
	private String telnetHost = null;

	@Setter
	private int telnetPort = 4242;

	@Setter
	private Duration ttl = Duration.ofSeconds(0);

	@Override
	public void reportMetrics(List<FormattedMetric> metrics)
	{
		MetricBuilder builder = MetricBuilder.getInstance();

		logger.debug("Reporting {} metrics", metrics.size());
		for (FormattedMetric metric : metrics)
		{
			long timeout = getTtlSeconds(metric.getProps().get(TTL_PROPERTY));

			logger.debug("Reporting {} samples for metrics {}", metric.getSamples().size(), metric);
			for (FormattedMetric.Sample sample : metric.getSamples())
			{
				Metric sendMetric = builder.addMetric(sample.getMetricName())
						.addTags(metric.getTags());

				if (timeout != 0)
					sendMetric.addTtl((int)timeout);

				MetricValue value = sample.getValue();
				logger.debug("Sending value {}", value);
				if (value instanceof LongValue)
					sendMetric.addDataPoint(sample.getTime().toEpochMilli(), ((LongValue)value).getValue());
				else if (value instanceof DoubleValue)
					sendMetric.addDataPoint(sample.getTime().toEpochMilli(), ((DoubleValue)value).getValue());
				else if (value instanceof StringValue)
					sendMetric.addDataPoint(sample.getTime().toEpochMilli(), value.getValueAsString());
			}
		}

		m_client.pushMetrics(builder);
	}

	/**
	 Resolves the ttl prop set on a metric source.  A plain number is seconds
	 (original behavior), otherwise the value is a hocon duration (ie 60s, 24h).
	 @param metricTtl ttl prop value, may be null
	 @return ttl in seconds, falls back to the sink ttl if not set or invalid
	 */
	long getTtlSeconds(String metricTtl)
	{
		if (metricTtl == null)
			return ttl.getSeconds();

		long seconds = m_ttlCache.computeIfAbsent(metricTtl, this::parseTtlSeconds);
		return (seconds != INVALID_TTL) ? seconds : ttl.getSeconds();
	}

	/**
	 @return ttl in seconds or INVALID_TTL.  Invalid values are cached as INVALID_TTL
	 so the error is only logged once and the fallback uses the current sink ttl.
	 */
	private long parseTtlSeconds(String value)
	{
		String trimmed = value.trim();

		Duration duration;
		try
		{
			if (PLAIN_NUMBER.matcher(trimmed).matches())
				return Long.parseLong(trimmed);

			duration = DurationParser.parse(trimmed);
		}
		catch (IllegalArgumentException e)  //includes NumberFormatException on overflow
		{
			logger.error("Invalid {} prop '{}', using sink ttl of {}", TTL_PROPERTY, value, ttl);
			return INVALID_TTL;
		}

		//Negative values or sub second values (ie "1.5" is parsed as 1.5ms) would
		//silently become a ttl of 0 (no ttl) or worse
		if (duration.isNegative() || (!duration.isZero() && duration.getSeconds() == 0))
		{
			logger.error("Invalid {} prop '{}', must be zero or at least one second, using sink ttl of {}",
					TTL_PROPERTY, value, ttl);
			return INVALID_TTL;
		}

		return duration.getSeconds();
	}

	@Override
	public Formatter getDefaultFormatter()
	{
		return DEFAULT_FORMATTER;
	}

	@Override
	public void init(MetricsContext context)
	{
		logger.info("Initializing Kairosdb client");
		if (telnetHost == null)
		{
			try
			{
				m_client = new HttpClient(hostUrl);
			}
			catch (MalformedURLException e)
			{
				logger.error("Malformed URL for Kairos client", e);
			}
		}
		else
		{
			try
			{
				m_client = new TelnetClientAdapter(new TelnetClient(telnetHost, telnetPort));
			}
			catch (IOException e)
			{
				e.printStackTrace();
			}
		}
	}

	@Override
	public void close() throws IOException
	{
		m_client.close();
	}

	@Override
	public String toString()
	{
		return "KairosSink{" +
				"telnetPort=" + telnetPort +
				", hostUrl='" + hostUrl + '\'' +
				", telnetHost='" + telnetHost + '\'' +
				'}';
	}
}
