package pl.maciejkopec.offlinemode.service;

import org.springframework.util.ClassUtils;

import java.lang.reflect.Proxy;
import java.util.Arrays;

/** Finds the type written by the user behind the object on which a method is invoked. */
final class TargetTypeResolver {

  private TargetTypeResolver() {}

  /**
   * Generated classes, for example JDK proxies used by declarative clients, have unstable names. For
   * them, the interface that provides the method is returned.
   */
  static Class<?> resolve(final Object target, final Class<?> declaringType) {
    if (target == null) {
      return declaringType;
    }

    final var type = ClassUtils.getUserClass(target);
    if (!Proxy.isProxyClass(type) && !type.isHidden()) {
      return type;
    }

    return Arrays.stream(ClassUtils.getAllInterfacesForClass(type))
        .filter(declaringType::isAssignableFrom)
        .findFirst()
        .orElse(declaringType);
  }
}
