package org.kairosdb.metrics4j.util;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DurationParserTest
{
	@Test
	public void testParseWithUnits()
	{
		assertThat(DurationParser.parse("30s")).isEqualTo(Duration.ofSeconds(30));
		assertThat(DurationParser.parse("10m")).isEqualTo(Duration.ofMinutes(10));
		assertThat(DurationParser.parse("10 minutes")).isEqualTo(Duration.ofMinutes(10));
		assertThat(DurationParser.parse("24h")).isEqualTo(Duration.ofHours(24));
	}

	@Test
	public void testParsePlainNumberIsMilliseconds()
	{
		assertThat(DurationParser.parse("600")).isEqualTo(Duration.ofMillis(600));
	}

	@Test
	public void testParseInvalid()
	{
		assertThatThrownBy(() -> DurationParser.parse("ten minutes")).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> DurationParser.parse("PT10M")).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> DurationParser.parse(null)).isInstanceOf(IllegalArgumentException.class);
	}
}
