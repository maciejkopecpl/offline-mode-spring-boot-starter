package pl.maciejkopec.offlinemode.service;

import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.beans.BeanUtils;
import org.springframework.context.expression.AnnotatedElementKey;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.util.ReflectionUtils;
import pl.maciejkopec.offlinemode.annotation.OfflineMode;
import pl.maciejkopec.offlinemode.expression.ExpressionEvaluator;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectWriter;
import tools.jackson.databind.SerializationFeature;

import java.lang.reflect.Method;
import java.lang.reflect.Type;
import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Generator used to create a key based on the method definition. <br>
 * It supports two modes: argument based and SPeL based. <br>
 * Argument based mode will generate key based on: type name, name of the method and method
 * parameters. Parameter types are added only when the method has annotated overloads with the same
 * number of parameters. <br>
 * SPeL mode use the SPeL expression defined in {@link OfflineMode#key()} to generate the key.
 */
@Slf4j
public class KeyGenerator {

  private static final String ARGUMENT_SEPARATOR = "~";

  private final ExpressionEvaluator evaluator = new ExpressionEvaluator();
  private final Map<AnnotatedElementKey, Boolean> overloadCache = new ConcurrentHashMap<>(64);
  private final ObjectWriter argumentWriter;

  public KeyGenerator(final ObjectMapper objectMapper) {
    // An object without visible properties would always be serialized to {}, so it has to fail.
    this.argumentWriter =
        objectMapper
            .writer()
            .with(
                SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS,
                SerializationFeature.FAIL_ON_EMPTY_BEANS);
  }

  public OfflineKey generate(final ProceedingJoinPoint joinPoint, final OfflineMode offlineMode) {
    final var METHOD = "generate(ProceedingJoinPoint, OfflineMode)";
    log.debug("Entering {}", METHOD);

    final var key =
        Objects.equals(offlineMode.key(), "")
            ? argumentBasedKey(joinPoint)
            : spelBasedKey(joinPoint, offlineMode);

    log.debug("Leaving {} key={}", METHOD, key);
    return key;
  }

  private OfflineKey spelBasedKey(
      final ProceedingJoinPoint joinPoint, final OfflineMode offlineMode) {
    final var METHOD = "spelBasedKey(ProceedingJoinPoint, OfflineMode)";
    log.debug("Entering {}", METHOD);

    final var signature = (MethodSignature) joinPoint.getSignature();
    final var method = signature.getMethod();
    final var targetClass = joinPoint.getTarget().getClass();
    final var evaluationContext =
        evaluator.createEvaluationContext(
            joinPoint.getTarget(), targetClass, method, joinPoint.getArgs());
    final var methodKey = new AnnotatedElementKey(method, targetClass);

    final var value = evaluator.key(offlineMode.key(), methodKey, evaluationContext);
    if (value == null) {
      log.debug("Leaving {}, expression evaluated to null", METHOD);
      return new OfflineKey(FileNameEncoder.NULL, null, false);
    }

    final var legacyName = value.toString();
    final var name = FileNameEncoder.shorten(FileNameEncoder.escape(legacyName));

    log.debug("Leaving {}", METHOD);
    return new OfflineKey(name, legacyName, false);
  }

  private OfflineKey argumentBasedKey(final ProceedingJoinPoint joinPoint) {
    final var METHOD = "argumentBasedKey(ProceedingJoinPoint)";
    log.debug("Entering {}", METHOD);

    final var method = ((MethodSignature) joinPoint.getSignature()).getMethod();
    final var declaringType = method.getDeclaringClass();
    final var targetType = TargetTypeResolver.resolve(joinPoint.getTarget(), declaringType);
    final boolean overloaded =
        overloadCache.computeIfAbsent(
            new AnnotatedElementKey(method, targetType),
            ignored -> hasAmbiguousOverload(method, targetType));

    final var arguments =
        Arrays.stream(joinPoint.getArgs())
            .map(this::generateArgument)
            .collect(Collectors.joining(ARGUMENT_SEPARATOR));
    final var methodName =
        overloaded ? method.getName() + parameterTypes(method) : method.getName();

    final var name =
        FileNameEncoder.shorten(
            String.format("%s_%s_%s", targetType.getName(), methodName, arguments));

    log.debug("Leaving {}", METHOD);
    return new OfflineKey(
        name,
        legacyArgumentBasedName(joinPoint),
        overloaded || !targetType.equals(declaringType));
  }

  private String generateArgument(final Object argument) {
    if (argument == null) {
      return FileNameEncoder.NULL;
    }

    if (BeanUtils.isSimpleValueType(argument.getClass())) {
      return FileNameEncoder.escape(argument.toString(), ARGUMENT_SEPARATOR);
    }

    try {
      return FileNameEncoder.hash(argumentWriter.writeValueAsString(argument));
    } catch (final JacksonException e) {
      log.warn(
          "Argument of type {} cannot be serialized, using its hashCode() in the key. Define key() in OfflineMode annotation if the key is not stable.",
          argument.getClass().getName(),
          e);
      return String.valueOf(argument.hashCode());
    }
  }

  private static boolean hasAmbiguousOverload(final Method method, final Class<?> targetType) {
    final var candidates =
        targetType.isInterface()
            ? targetType.getMethods()
            : ReflectionUtils.getUniqueDeclaredMethods(targetType);

    return Arrays.stream(candidates)
        .filter(candidate -> !candidate.isBridge())
        .filter(candidate -> candidate.getName().equals(method.getName()))
        .filter(candidate -> candidate.getParameterCount() == method.getParameterCount())
        .filter(
            candidate ->
                !Arrays.equals(candidate.getParameterTypes(), method.getParameterTypes()))
        .map(candidate -> AnnotatedElementUtils.findMergedAnnotation(candidate, OfflineMode.class))
        .anyMatch(annotation -> annotation != null && annotation.key().isEmpty());
  }

  private static String parameterTypes(final Method method) {
    return Arrays.stream(method.getParameterTypes())
        .map(Type::getTypeName)
        .collect(Collectors.joining(",", "(", ")"));
  }

  /** Name generated by versions up to 3.0.x, which failed for {@code null} arguments. */
  private static String legacyArgumentBasedName(final ProceedingJoinPoint joinPoint) {
    if (Arrays.stream(joinPoint.getArgs()).anyMatch(Objects::isNull)) {
      return null;
    }

    final var arguments =
        Arrays.stream(joinPoint.getArgs())
            .map(
                argument ->
                    BeanUtils.isSimpleProperty(argument.getClass())
                        ? argument.toString()
                        : String.valueOf(argument.hashCode()))
            .collect(Collectors.joining(ARGUMENT_SEPARATOR));

    return String.format(
        "%s_%s_%s",
        joinPoint.getSignature().getDeclaringTypeName(),
        joinPoint.getSignature().getName(),
        arguments);
  }
}
