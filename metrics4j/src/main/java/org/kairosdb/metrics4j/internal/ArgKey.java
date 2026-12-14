package org.kairosdb.metrics4j.internal;

import java.util.List;

/**
 * Defines the source of the metric, used as a key locating the right collector
 * and for determining configuration.
 */
public interface ArgKey
{
	List<String> getConfigPath();

	String getMethodName();

	String getClassName();

	String getSimpleClassName();
}
