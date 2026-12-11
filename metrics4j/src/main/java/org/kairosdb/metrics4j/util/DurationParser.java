package org.kairosdb.metrics4j.util;

import com.typesafe.config.ConfigException;
import com.typesafe.config.ConfigFactory;
import com.typesafe.config.ConfigValueFactory;

import java.time.Duration;

/**
 Parses durations using the hocon duration format (ie 10m, 30s, 1h).
 See https://github.com/lightbend/config/blob/master/HOCON.md#duration-format

 Plugins should use this class rather than the config library directly as
 the config library is shaded within the metrics4j jar.
 */
public class DurationParser
{
	private static final String DURATION_KEY = "duration";

	private DurationParser()
	{
	}

	/**
	 @param value Duration string, a number without units is milliseconds
	 @return Parsed duration
	 @throws IllegalArgumentException if the value is not a valid duration
	 */
	public static Duration parse(String value)
	{
		if (value == null)
			throw new IllegalArgumentException("Duration value is null");

		try
		{
			return ConfigFactory.empty()
					.withValue(DURATION_KEY, ConfigValueFactory.fromAnyRef(value))
					.getDuration(DURATION_KEY);
		}
		catch (ConfigException e)
		{
			throw new IllegalArgumentException("Invalid duration '" + value + "'", e);
		}
	}
}
