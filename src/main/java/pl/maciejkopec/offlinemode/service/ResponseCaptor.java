package pl.maciejkopec.offlinemode.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.GenericTypeResolver;
import pl.maciejkopec.offlinemode.annotation.OfflineMode;
import pl.maciejkopec.offlinemode.config.OfflineModeConfiguration;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.ObjectMapper;

import java.util.Collection;
import java.util.Map;

import static pl.maciejkopec.offlinemode.config.OfflineModeConfiguration.Mode;
import static pl.maciejkopec.offlinemode.config.OfflineModeConfiguration.Mode.LEARNING;

@RequiredArgsConstructor
@Slf4j
public class ResponseCaptor {

  private final KeyGenerator keyGenerator;
  private final FileHandler fileHandler;
  private final OfflineModeConfiguration configuration;
  private final ObjectMapper objectMapper;

  public Object capture(final ProceedingJoinPoint joinPoint, final OfflineMode offlineMode)
      throws Throwable {
    final var METHOD = "capture(ProceedingJoinPoint, OfflineMode)";
    log.debug("Entering {}", METHOD);

    final var key = keyGenerator.generate(joinPoint, offlineMode);

    if (!LEARNING.equals(configuration.getMode())) {
      final var json = fileHandler.read(key);
      if (json.isPresent()) {
        final var value =
            objectMapper.<Object>readValue(json.get(), resolveReturnType(joinPoint, offlineMode));

        log.debug("Leaving {}, read existing file for key={}", METHOD, key);
        return value;
      }
    }

    if (!Mode.isLearningEnabled(configuration.getMode())) {
      log.warn(
          "No captured data found for '{}' in {}, calling actual method. Switch to '{}' mode to generate offline file.",
          key.name(),
          configuration.getPath(),
          LEARNING);
      return joinPoint.proceed();
    }

    final var object = joinPoint.proceed();
    save(key, object);

    log.debug("Leaving {}", METHOD);
    return object;
  }

  /** The actual call has already succeeded, so a problem with recording it must not break it. */
  private void save(final OfflineKey key, final Object object) {
    final String serializedObject;
    try {
      serializedObject = objectMapper.writeValueAsString(object);
    } catch (final JacksonException e) {
      log.error("Failed to serialize a response for key {}", key.name(), e);
      return;
    }

    fileHandler.write(key, serializedObject);
  }

  private JavaType resolveReturnType(
      final ProceedingJoinPoint joinPoint, final OfflineMode offlineMode) {
    final var METHOD = "resolveReturnType(ProceedingJoinPoint, OfflineMode)";
    log.debug("Entering {}", METHOD);

    final var method = ((MethodSignature) joinPoint.getSignature()).getMethod();
    final var targetType =
        TargetTypeResolver.resolve(joinPoint.getTarget(), method.getDeclaringClass());
    final var typeFactory = objectMapper.getTypeFactory();
    final var declaredType =
        typeFactory.constructType(
            GenericTypeResolver.resolveType(method.getGenericReturnType(), targetType));

    final var rawClass = declaredType.getRawClass();
    final var elementType = override(offlineMode.elementClass(), declaredType.getContentType());

    final JavaType type;
    if (Void.class.equals(offlineMode.elementClass())
        && Void.class.equals(offlineMode.keyClass())) {
      type = declaredType;
    } else if (Map.class.isAssignableFrom(rawClass)) {
      type =
          typeFactory.constructMapType(
              rawClass.asSubclass(Map.class),
              override(offlineMode.keyClass(), declaredType.getKeyType()),
              elementType);
    } else if (Collection.class.isAssignableFrom(rawClass)) {
      type = typeFactory.constructCollectionType(rawClass.asSubclass(Collection.class), elementType);
    } else if (rawClass.isArray()) {
      type = typeFactory.constructArrayType(elementType);
    } else {
      type = declaredType;
    }

    log.debug("Leaving {}, type={}", METHOD, type);
    return type;
  }

  private JavaType override(final Class<?> explicitClass, final JavaType declaredType) {
    return Void.class.equals(explicitClass)
        ? declaredType
        : objectMapper.getTypeFactory().constructType(explicitClass);
  }
}
