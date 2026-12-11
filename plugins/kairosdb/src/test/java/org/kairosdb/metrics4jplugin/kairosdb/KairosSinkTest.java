package org.kairosdb.metrics4jplugin.kairosdb;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class KairosSinkTest
{
	@Test
	public void testTtlNotSetUsesSinkTtl()
	{
		KairosSink sink = new KairosSink();
		sink.setTtl(Duration.ofHours(1));

		assertThat(sink.getTtlSeconds(null)).isEqualTo(3600);
	}

	@Test
	public void testTtlPlainNumberIsSeconds()
	{
		KairosSink sink = new KairosSink();

		assertThat(sink.getTtlSeconds("60")).isEqualTo(60);
	}

	@Test
	public void testTtlHoconDuration()
	{
		KairosSink sink = new KairosSink();

		assertThat(sink.getTtlSeconds("60s")).isEqualTo(60);
		assertThat(sink.getTtlSeconds("24h")).isEqualTo(86400);
		assertThat(sink.getTtlSeconds("2 days")).isEqualTo(172800);
	}

	@Test
	public void testTtlInvalidUsesSinkTtl()
	{
		KairosSink sink = new KairosSink();
		sink.setTtl(Duration.ofMinutes(5));

		assertThat(sink.getTtlSeconds("forever")).isEqualTo(300);
	}

	@Test
	public void testTtlNegativeUsesSinkTtl()
	{
		KairosSink sink = new KairosSink();
		sink.setTtl(Duration.ofMinutes(5));

		assertThat(sink.getTtlSeconds("-60s")).isEqualTo(300);
	}

	@Test
	public void testTtlSubSecondUsesSinkTtl()
	{
		KairosSink sink = new KairosSink();
		sink.setTtl(Duration.ofMinutes(5));

		assertThat(sink.getTtlSeconds("1.5")).isEqualTo(300);
		assertThat(sink.getTtlSeconds("500ms")).isEqualTo(300);
	}

	@Test
	public void testTtlZeroAllowed()
	{
		KairosSink sink = new KairosSink();
		sink.setTtl(Duration.ofMinutes(5));

		assertThat(sink.getTtlSeconds("0")).isEqualTo(0);
		assertThat(sink.getTtlSeconds("0s")).isEqualTo(0);
	}

	@Test
	public void testInvalidTtlFallbackNotCached()
	{
		KairosSink sink = new KairosSink();
		sink.setTtl(Duration.ofMinutes(5));
		assertThat(sink.getTtlSeconds("forever")).isEqualTo(300);

		sink.setTtl(Duration.ofMinutes(10));
		assertThat(sink.getTtlSeconds("forever")).isEqualTo(600);
	}
}
