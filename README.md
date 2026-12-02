<h1 align="center">  
Offline Mode for Spring Boot
</h1>
<p align="center">
A Spring Boot starter that lets your application run without calling external services.</p>

[![Quality Gate Status](https://sonarcloud.io/api/project_badges/measure?project=maciejkopecpl_offline-mode-spring-boot-starter&metric=alert_status)](https://sonarcloud.io/summary/new_code?id=maciejkopecpl_offline-mode-spring-boot-starter)
[![Maintainability Rating](https://sonarcloud.io/api/project_badges/measure?project=maciejkopecpl_offline-mode-spring-boot-starter&metric=sqale_rating)](https://sonarcloud.io/summary/new_code?id=maciejkopecpl_offline-mode-spring-boot-starter)
[![Reliability Rating](https://sonarcloud.io/api/project_badges/measure?project=maciejkopecpl_offline-mode-spring-boot-starter&metric=reliability_rating)](https://sonarcloud.io/summary/new_code?id=maciejkopecpl_offline-mode-spring-boot-starter)
[![Coverage](https://sonarcloud.io/api/project_badges/measure?project=maciejkopecpl_offline-mode-spring-boot-starter&metric=coverage)](https://sonarcloud.io/summary/new_code?id=maciejkopecpl_offline-mode-spring-boot-starter)
[![Build](https://github.com/maciejkopecpl/offline-mode-spring-boot-starter/actions/workflows/build.yml/badge.svg)](https://github.com/maciejkopecpl/offline-mode-spring-boot-starter/actions/workflows/build.yml)

## 🚀 Quick start

1. Add the dependency to your project.

### Maven

```xml

<dependency>
    <groupId>pl.maciejkopec</groupId>
    <artifactId>offline-mode-spring-boot-starter</artifactId>
    <version>3.0.1</version>
</dependency>
```

### Gradle

```groovy
implementation 'pl.maciejkopec:offline-mode-spring-boot-starter:3.0.1'
```

2. Enable Offline Mode in `learning` mode.

In `application.yaml`:

```yaml
offline-mode:
  mode: learning
  enabled: true
```

3. Annotate a method with `@OfflineMode`.

```java

@Service
class DemoService {

    @OfflineMode
    public String demo() {
        return "test" + LocalDate.now();
    }
}
```

4. Run your application. The starter captures the method's return value and stores it in the configured directory, which defaults to `offline`.
5. Switch Offline Mode to `serving` mode.

In `application.yaml`:

```yaml
offline-mode:
  mode: serving
  enabled: true
```

If a matching response file exists, the `demo()` method is not executed. Instead, the return value recorded in the previous step is loaded from that file. If no matching file exists, the method runs as usual.

See the [documentation](https://github.com/maciejkopecpl/offline-mode-spring-boot-starter/wiki) for more examples.

## ✔️ Requirements
#### Version 3.x
- Spring Boot 4
- Java 21

#### Version 2.x
- Spring Boot 3
- Java 21

#### Version 1.x
- Spring Boot 2
- Java 16

## 🧐 Why use Offline Mode?

This starter is useful whenever you need to avoid calls to external services or databases. For example, you can use it:

* when some of your application's dependencies are unavailable in your local environment;
* to avoid using services that charge per request;
* when an unstable development environment is slowing down your work;
* when data is unreliable or difficult to reproduce;
* while building a proof of concept (PoC);
* when a service you depend on is not ready yet and you need to simulate its responses.

### 💡 Why not use a cache?

With a cache, you first need to make a call to populate it. If the response depends on the input parameters, you may need to make many calls to capture the data you need. Caches are also primarily designed to avoid repeated, expensive calls; cached data generally remains unchanged until it is refreshed.

With this starter, you can prepare response data yourself. Run your application in `learning` mode to capture responses, or create the response files from scratch. You can provide multiple responses for different input parameters, making this starter useful for development and testing.

### ⚠️ Limitations
Maps with complex keys are not supported.

### ⛔ Production use

This starter is not intended for production use. It is designed to address problems in development and other lower environments, or in proof-of-concept projects. If your production application cannot rely on a service, use a different solution.

This starter is not a replacement for a caching solution.

## Release

Run the `Publish` workflow on `master` and select a version increment (the default is `patch`). It creates a `release/<version>` branch and a pull request with the version changes. Review and merge the pull request into `master` to build and publish the merged commit to Sonatype. After a successful publication, the workflow creates a `v<version>` GitHub release with generated release notes.

The workflow needs either *Settings → Actions → General → Allow GitHub Actions to create and approve pull requests* enabled, or a `RELEASE_PR_TOKEN` secret (a fine-grained PAT with `pull-requests: write`). With the token, the `Build` checks also run on the release pull request.

GitHub Actions must be allowed to create pull requests in the repository settings. Checks for pull requests created with `GITHUB_TOKEN` may require approval from a user with write access. Merge the pull request as a user: events caused by `GITHUB_TOKEN` do not trigger the publication workflow. The existing Sonatype and signing secrets must also be configured.

## 👨‍⚖️ License

[MIT](LICENSE)
  <p align="center" style="font-style: italic;">
Feel free to use any part of this repository.
</p>
