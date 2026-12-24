package pl.maciejkopec.offlinemode.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.core.MethodIntrospector;
import org.springframework.core.ReactiveAdapterRegistry;
import org.springframework.core.ResolvableType;
import org.springframework.core.annotation.AnnotatedElementUtils;
import pl.maciejkopec.offlinemode.annotation.OfflineMode;

import java.lang.reflect.Method;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Flow;
import java.util.concurrent.Future;
import java.util.stream.BaseStream;

@Slf4j
public class AnnotationUsageValidation implements BeanPostProcessor {

  private static final List<Class<?>> UNSUPPORTED_TYPES =
      List.of(Future.class, CompletionStage.class, Flow.Publisher.class, BaseStream.class);

  @Override
  public Object postProcessAfterInitialization(final Object bean, final String beanName)
      throws BeansException {
    final var type = AopUtils.getTargetClass(bean);

    findAnnotatedMethods(type)
        .forEach((method, offlineMode) -> validateOfflineModeUsage(type, method, offlineMode));

    return bean;
  }

  private static Map<Method, OfflineMode> findAnnotatedMethods(final Class<?> type) {
    try {
      return MethodIntrospector.selectMethods(
          type,
          (MethodIntrospector.MetadataLookup<OfflineMode>)
              method -> AnnotatedElementUtils.findMergedAnnotation(method, OfflineMode.class));
    } catch (final IllegalStateException | LinkageError e) {
      // A bean may refer to optional classes that are missing from the classpath.
      log.debug("Could not introspect methods of {}", type, e);
      return Map.of();
    }
  }

  private static void validateOfflineModeUsage(
      final Class<?> type, final Method method, final OfflineMode offlineMode) {
    final var METHOD = "validateOfflineModeUsage(Class, Method, OfflineMode)";
    log.debug("Entering {}", METHOD);

    final var returnType = ResolvableType.forMethodReturnType(method, type);
    final var returnClass = returnType.resolve(method.getReturnType());

    if (isUnsupported(returnClass)) {
      throw misconfigured(
          "OfflineMode does not support asynchronous, reactive and stream return types", method);
    }

    if (Map.class.isAssignableFrom(returnClass)) {
      if (isMissing(offlineMode.keyClass(), returnType.asMap().getGeneric(0))) {
        throw misconfigured("Define keyClass() in OfflineMode annotation", method);
      }
      if (isMissing(offlineMode.elementClass(), returnType.asMap().getGeneric(1))) {
        throw misconfigured("Define elementClass() in OfflineMode annotation", method);
      }
    } else if (Collection.class.isAssignableFrom(returnClass)
        && isMissing(offlineMode.elementClass(), returnType.asCollection().getGeneric(0))) {
      throw misconfigured("Define elementClass() in OfflineMode annotation", method);
    }

    log.debug("Leaving {} returnType={} offlineMode={}", METHOD, returnType, offlineMode);
  }

  private static boolean isUnsupported(final Class<?> returnClass) {
    return UNSUPPORTED_TYPES.stream().anyMatch(type -> type.isAssignableFrom(returnClass))
        || (!Object.class.equals(returnClass)
            && ReactiveAdapterRegistry.getSharedInstance().getAdapter(returnClass) != null);
  }

  /** The type has to be defined explicitly only if it cannot be read from the method signature. */
  private static boolean isMissing(final Class<?> explicitClass, final ResolvableType declared) {
    return Void.class.equals(explicitClass) && declared.resolve() == null;
  }

  private static IllegalArgumentException misconfigured(final String message, final Method method) {
    return new IllegalArgumentException(message + ": " + method.toGenericString());
  }
}
