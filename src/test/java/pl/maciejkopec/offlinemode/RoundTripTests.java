package pl.maciejkopec.offlinemode;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.util.AopTestUtils;
import pl.maciejkopec.offlinemode.annotation.OfflineMode;
import pl.maciejkopec.offlinemode.test.TestRecord;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

/** Records a response, restarts the context and checks that the response is served from a file. */
@DisplayName("Learning, restart and serving")
class RoundTripTests {

  @TempDir private Path directory;

  static Stream<Arguments> calls() {
    return Stream.of(
        call("null argument", s -> s.text(null)),
        call("text 'null'", s -> s.text("null")),
        call("space", s -> s.text("a b")),
        call("percent", s -> s.text("50%")),
        call("encoded space", s -> s.text("a%20b")),
        call("hash", s -> s.text("a#b")),
        call("question mark", s -> s.text("a?b")),
        call("URL", s -> s.text("https://example.com/users?id=1")),
        call("parent directory", s -> s.text("x/../../escaped")),
        call("Polish letters", s -> s.text("zażółć gęślą jaźń")),
        call("long text", s -> s.text("ż".repeat(1000))),
        call("array argument", s -> s.array(new String[] {"a", "b"})),
        call("argument without hashCode", s -> s.object(new WithoutHashCode("a"))),
        call("SpEL null", s -> s.spel(null)),
        call("SpEL URL", s -> s.spel("https://example.com/../a")),
        call("list", Service::list),
        call("nested generics", Service::nested),
        call("optional", Service::optional),
        call("empty optional", Service::emptyOptional),
        call("map", Service::map),
        call("array", s -> List.of(s.records())),
        call("byte array", s -> new String(s.bytes())),
        call("null response", Service::nullResponse));
  }

  private static Arguments call(final String name, final Function<Service, Object> function) {
    return arguments(name, function);
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("calls")
  void shouldServeRecordedResponse(final String name, final Function<Service, Object> call) {
    final Object recorded;
    try (var context = start("learning", directory.toString())) {
      recorded = call.apply(context.getBean(Service.class));
      assertThat(realCalls(context)).isEqualTo(1);
    }

    try (var context = start("serving", directory.toString())) {
      assertThat(call.apply(context.getBean(Service.class))).isEqualTo(recorded);
      assertThat(realCalls(context)).isZero();
    }
  }

  @Test
  void shouldNotMixUpDifferentCalls() {
    final List<Function<ConfigurableApplicationContext, Object>> calls =
        List.of(
            c -> c.getBean(Service.class).overloaded("1"),
            c -> c.getBean(Service.class).overloaded(1),
            c -> c.getBean(Service.class).text(null),
            c -> c.getBean(Service.class).text("null"),
            c -> c.getBean(Service.class).text("a/b"),
            c -> c.getBean(Service.class).text("a=2Fb"),
            c -> c.getBean(Service.class).two("a~b", "c"),
            c -> c.getBean(Service.class).two("a", "b~c"),
            c -> c.getBean(Service.class).text("x".repeat(1000) + "1"),
            c -> c.getBean(Service.class).text("x".repeat(1000) + "2"),
            c -> c.getBean(First.class).inherited(),
            c -> c.getBean(Second.class).inherited());

    final List<Object> recorded;
    try (var context = start("learning", directory.toString())) {
      recorded = calls.stream().map(call -> call.apply(context)).toList();
    }

    try (var context = start("serving", directory.toString())) {
      assertThat(calls.stream().map(call -> call.apply(context)).toList()).isEqualTo(recorded);
      assertThat(realCalls(context)).isZero();
    }
    assertThat(recorded).doesNotHaveDuplicates();
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "file:./"})
  void shouldUseWorkingDirectoryForRelativePath(final String prefix) throws IOException {
    final var relative = Path.of("build/tmp/offline-" + System.nanoTime());
    try (var context = start("learning", prefix + relative)) {
      context.getBean(Service.class).text("a");
    }

    final var file = relative.resolve(Service.class.getName() + "_text_a.json");
    assertThat(file).hasContent("\"live a\"");
    Files.delete(file);
    Files.delete(relative);
  }

  @Test
  void shouldReadClasspathForPathWithoutPrefix() {
    try (var context = start("serving", "data/serving")) {
      assertThat(context.getBean(Service.class).classpathResource().value())
          .isEqualTo("static_value");
    }
  }

  @Test
  void shouldReadFileWithLegacyName() throws IOException {
    write(Service.class.getName() + "_text_a%20b.json", "\"legacy\"");
    write("folder/key.json", "\"legacy\"");

    try (var context = start("serving", directory.toString())) {
      assertThat(context.getBean(Service.class).text("a%20b")).isEqualTo("legacy");
      assertThat(context.getBean(Service.class).spel("folder/key")).isEqualTo("legacy");
      assertThat(realCalls(context)).isZero();
    }
  }

  @Test
  void shouldIgnoreAmbiguousLegacyFile() throws IOException {
    write(Service.class.getName() + "_overloaded_1.json", "7");
    write(Parent.class.getName() + "_inherited_.json", "\"legacy\"");

    try (var context = start("serving", directory.toString())) {
      assertThat(context.getBean(Service.class).overloaded("1")).isEqualTo("text");
      assertThat(context.getBean(First.class).inherited()).isEqualTo("first");
    }
  }

  @Test
  void shouldNotReadLegacyFileOutsideOfDirectory() throws IOException {
    write("secret.json", "\"secret\"");

    try (var context = start("serving", directory.resolve("data").toString())) {
      assertThat(context.getBean(Service.class).spel("../secret")).isEqualTo("live ../secret");
    }
  }

  @Test
  void shouldReturnResponseWhenItCannotBeRecorded() {
    try (var context = start("learning", directory.toString())) {
      assertThat(context.getBean(Service.class).cyclic()).isNotNull();
    }
    assertThat(directory).isEmptyDirectory();
  }

  @Test
  void shouldUseInterfaceNameForGeneratedClasses() {
    try (var context = start("learning", directory.toString())) {
      assertThat(context.getBean(Client.class).fetch("a")).isEqualTo("fetched");
    }
    assertThat(directory.resolve(Client.class.getName() + "_fetch_a.json")).exists();
  }

  @Test
  void shouldRunBeforeAspectsWithDefaultOrder() {
    try (var context = start("learning", directory.toString())) {
      context.getBean(Service.class).text("a");
      assertThat(context.getBean(DefaultOrderAspect.class).calls).isEqualTo(1);
    }

    try (var context = start("serving", directory.toString())) {
      context.getBean(Service.class).text("a");
      assertThat(context.getBean(DefaultOrderAspect.class).calls).isZero();
    }
  }

  private void write(final String name, final String content) throws IOException {
    final var file = directory.resolve(name);
    Files.createDirectories(file.getParent());
    Files.writeString(file, content);
  }

  private static int realCalls(final ConfigurableApplicationContext context) {
    return AopTestUtils.<Service>getUltimateTargetObject(context.getBean(Service.class)).calls;
  }

  private static ConfigurableApplicationContext start(final String mode, final String path) {
    return new SpringApplicationBuilder(Application.class)
        .web(WebApplicationType.NONE)
        .run(
            "--offline-mode.enabled=true",
            "--offline-mode.mode=" + mode,
            "--offline-mode.path=" + path);
  }

  @Configuration(proxyBeanMethods = false)
  @EnableAutoConfiguration
  static class Application {

    @Bean
    Service service() {
      return new Service();
    }

    @Bean
    First first() {
      return new First();
    }

    @Bean
    Second second() {
      return new Second();
    }

    @Bean
    Client client() {
      return (Client)
          Proxy.newProxyInstance(
              Client.class.getClassLoader(),
              new Class<?>[] {Client.class},
              (proxy, method, args) ->
                  switch (method.getName()) {
                    case "fetch" -> "fetched";
                    case "hashCode" -> 1;
                    case "equals" -> proxy == args[0];
                    default -> "client";
                  });
    }

    @Bean
    DefaultOrderAspect defaultOrderAspect() {
      return new DefaultOrderAspect();
    }
  }

  @Aspect
  static class DefaultOrderAspect {

    int calls;

    @Around("execution(* pl.maciejkopec.offlinemode.RoundTripTests.Service.*(..))")
    Object around(final ProceedingJoinPoint joinPoint) throws Throwable {
      calls++;
      return joinPoint.proceed();
    }
  }

  public interface Client {
    @OfflineMode
    String fetch(String id);
  }

  public abstract static class Parent {

    protected abstract String name();

    @OfflineMode
    public String inherited() {
      return name();
    }
  }

  public static class First extends Parent {
    @Override
    protected String name() {
      return "first";
    }
  }

  public static class Second extends Parent {
    @Override
    protected String name() {
      return "second";
    }
  }

  public static class WithoutHashCode {
    private final String value;

    WithoutHashCode(final String value) {
      this.value = value;
    }

    public String getValue() {
      return value;
    }
  }

  public static class Cyclic {
    public Cyclic getSelf() {
      return this;
    }
  }

  public static class Service {

    int calls;

    private <T> T live(final T value) {
      calls++;
      return value;
    }

    @OfflineMode
    public String text(final String argument) {
      return live(argument == null ? "live without argument" : "live " + argument);
    }

    @OfflineMode
    public String two(final String first, final String second) {
      return live(first + " and " + second);
    }

    @OfflineMode
    public String array(final String[] argument) {
      return live("array");
    }

    @OfflineMode
    public String object(final WithoutHashCode argument) {
      return live("object");
    }

    @OfflineMode
    public Object overloaded(final String argument) {
      return live("text");
    }

    @OfflineMode
    public Integer overloaded(final int argument) {
      return live(7);
    }

    @OfflineMode(key = "#argument")
    public String spel(final String argument) {
      return live("live " + argument);
    }

    @OfflineMode(key = "'prefix_test_parameter'")
    public TestRecord classpathResource() {
      return live(new TestRecord("live"));
    }

    @OfflineMode
    public List<TestRecord> list() {
      return live(List.of(new TestRecord("a")));
    }

    @OfflineMode
    public Map<String, List<TestRecord>> nested() {
      return live(Map.of("key", List.of(new TestRecord("a"))));
    }

    @OfflineMode
    public Optional<TestRecord> optional() {
      return live(Optional.of(new TestRecord("a")));
    }

    @OfflineMode
    public Optional<TestRecord> emptyOptional() {
      return live(Optional.empty());
    }

    @OfflineMode
    public Map<Integer, TestRecord> map() {
      return live(Map.of(1, new TestRecord("a")));
    }

    @OfflineMode
    public TestRecord[] records() {
      return live(new TestRecord[] {new TestRecord("a")});
    }

    @OfflineMode
    public byte[] bytes() {
      return live("bytes".getBytes());
    }

    @OfflineMode
    public String nullResponse() {
      return live(null);
    }

    @OfflineMode
    public Cyclic cyclic() {
      return live(new Cyclic());
    }
  }
}
