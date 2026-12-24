package pl.maciejkopec.offlinemode;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;
import pl.maciejkopec.offlinemode.annotation.OfflineMode;
import pl.maciejkopec.offlinemode.config.AnnotationUsageValidation;
import pl.maciejkopec.offlinemode.test.TestFullDto;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@ExtendWith(MockitoExtension.class)
class AnnotationUsageValidationTest {

  @InjectMocks private AnnotationUsageValidation annotationUsageValidation;

  @Test
  void shouldThrowExceptionWhenMissingElementClass() {
    final var object = new TestClassMisconfiguredCollection();
    IllegalArgumentException exception =
        assertThrows(
            IllegalArgumentException.class,
            () -> annotationUsageValidation.postProcessAfterInitialization(object, null));

    assertThat(exception).hasMessageContaining("Define elementClass() in OfflineMode annotation");
  }

  @Test
  void shouldThrowExceptionWhenMissingKeyClass() {
    final var object = new TestClassMisconfiguredMap();
    IllegalArgumentException exception =
        assertThrows(
            IllegalArgumentException.class,
            () -> annotationUsageValidation.postProcessAfterInitialization(object, null));

    assertThat(exception).hasMessageContaining("Define keyClass() in OfflineMode annotation");
  }

  @Test
  void shouldThrowExceptionForAsynchronousReturnType() {
    final var object = new TestClassAsynchronous();
    IllegalArgumentException exception =
        assertThrows(
            IllegalArgumentException.class,
            () -> annotationUsageValidation.postProcessAfterInitialization(object, null));

    assertThat(exception).hasMessageContaining("does not support asynchronous");
  }

  @Test
  void shouldAcceptTypesDefinedInMethodSignature() {
    final var object = new TestClassGeneric();

    assertThat(annotationUsageValidation.postProcessAfterInitialization(object, null))
        .isSameAs(object);
  }

  private static class TestClassAsynchronous {

    @OfflineMode
    private CompletableFuture<TestFullDto> test() {
      return CompletableFuture.completedFuture(null);
    }
  }

  private static class TestClassGeneric {

    @OfflineMode
    private List<TestFullDto> list() {
      return List.of();
    }

    @OfflineMode
    private Map<String, TestFullDto> map() {
      return Map.of();
    }
  }

  private static class TestClassMisconfiguredCollection {

    @OfflineMode
    private List test() {
      return List.of();
    }
  }

  private static class TestClassMisconfiguredMap {

    @OfflineMode
    private Map test() {
      return Map.of();
    }
  }
}
