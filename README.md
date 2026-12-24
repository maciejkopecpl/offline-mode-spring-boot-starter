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
    <version>3.0.2</version>
</dependency>
```

### Gradle

```groovy
implementation 'pl.maciejkopec:offline-mode-spring-boot-starter:3.0.2'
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

4. Run your application. The starter captures the method's return value and stores it in the configured directory, which defaults to `offline` in the working directory of the application.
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
#### Version 4.x
- Spring Boot 4
- Java 21

#### Version 3.x
- Spring Boot 4
- Java 21

#### Version 2.x
- Spring Boot 3
- Java 21

#### Version 1.x
- Spring Boot 2
- Java 16

## ⬆️ Migrating from 3.x to 4.x

Most applications only need to change the version. Check the points below if they apply to you.

| If you | Then |
|---|---|
| use `@OfflineMode` on methods returning asynchronous, reactive or stream types (`CompletableFuture`, `Mono`, `Stream`) | Move the annotation to a method that returns the value directly. Otherwise, the application fails at startup. |
| have recordings of overloaded methods with the same number of parameters, or of methods inherited from another class | Rename the files to the names given in the logged warnings, or record them again. Until then, the old files are ignored and **the actual method is called**. |
| set `offline-mode.path` without a prefix, or use the default | New recordings are saved in the file system, relative to the working directory. Add the `classpath:` prefix to keep saving them on the classpath. Existing recordings are still found in the old location. |
| use `KeyGenerator` or `FileHandler` directly | Adjust your code to their new signatures. |

Also note that:

* Other recordings with old names are still read. If you record them again, a file with a new name may be created next to the old one. See [File names](#-file-names).
* A recorded response is now served before aspects with the default order run, so transactions and caching are skipped for that call.
* `elementClass` and `keyClass` are no longer needed for types such as `List<User>`. You can keep them.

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

### 📁 Location of response files

| `offline-mode.path` | Location |
|---|---|
| `offline` (default), `/data/offline` | Directory in the file system. Relative paths start in the working directory. |
| `file:./offline` | Same as above. |
| `classpath:offline` | Directory on the classpath. |

If a file is not found for a path without a prefix, the location used by versions up to 3.0.x (usually the classpath) is also checked.

### 🔑 File names

By default, a file is named `<class>_<method>_<arguments>.json`, with arguments separated by `~`:

* simple values (text, numbers, dates, enums) are used as they are, except for `~`, control characters, non-ASCII characters and `/ \ : * ? " < > | % # =`, which are replaced with `=` and the hexadecimal code of each UTF-8 byte, for example `=2F` for `/`;
* `null` is written as `=null`;
* other objects are replaced with a hash of their JSON form, so properties ignored by Jackson do not affect the name;
* if there are annotated overloads with the same number of parameters, parameter types are added after the method name, for example `find(java.lang.String)`;
* long names are shortened and end with a hash.

Use `@OfflineMode(key = "...")` with a SpEL expression to define your own name. The easiest way to learn a name is to run the application in `learning` mode, or to check the warning logged in `serving` mode when a file is missing.

Files with names created by versions up to 3.0.x are still read. The only exceptions are overloaded and inherited methods, because their old names could belong to a different method. A warning with the new name is logged for them.

### ⚠️ Limitations
* Maps with complex keys are not supported.
* Asynchronous, reactive and stream return types (such as `CompletableFuture`, `Mono` or `Stream`) are not supported and fail at startup.
* Methods are intercepted by Spring proxies, so `this.method()` calls inside the same bean are not intercepted.
* `elementClass` and `keyClass` are needed only for raw collections and maps, or to deserialize elements to a more specific class.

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
