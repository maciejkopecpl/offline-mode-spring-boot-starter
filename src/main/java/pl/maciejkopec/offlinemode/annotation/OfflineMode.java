package pl.maciejkopec.offlinemode.annotation;

import java.lang.annotation.*;

@Target({ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface OfflineMode {
  /** Spring Expression Language (SpEL) expression for computing the key dynamically. */
  String key() default "";

  /**
   * Class type of the element of the Collection (like List or Set) or array, or the type of the map
   * value. By default, it is read from the return type of the method. Define it for raw types, or
   * when elements should be deserialized to a more specific class.
   */
  Class<?> elementClass() default Void.class;

  /**
   * Class type of the map's key. Only simple types are supported (String, Integer etc). By default,
   * it is read from the return type of the method.
   */
  Class<?> keyClass() default Void.class;
}
