package cc.asylum.iridium.config.schema;

/**
 * Supported value types for configuration properties discovered in a
 * {@link ConfigSchema}.
 */
public enum ConfigValueType {
  STRING,
  BOOLEAN,
  INT,
  LONG,
  DOUBLE,
  FLOAT,
  SHORT,
  BYTE,
  ENUM,
  LIST,
  SET,
  MAP
}
