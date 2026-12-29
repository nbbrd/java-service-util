# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Fixed

- Fix invalid Java generated for escaped `@ServiceId` patterns [#665](https://github.com/nbbrd/java-service-util/issues/665)
- Fix duplicate or misplaced loaders for nested service definitions [#666](https://github.com/nbbrd/java-service-util/issues/666)
- Fix batch providers overwrite each other’s service registration [#667](https://github.com/nbbrd/java-service-util/issues/667)
- Fix invalid generated code for class supertypes and iterator batches [#668](https://github.com/nbbrd/java-service-util/issues/668)

## [2.1.0] - 2026-04-17

This release reduces boilerplate by enabling service identification, automatic delegate generation from enums/fields/methods, and flexible batch method signatures.

### Added

- Add backend method for backends that do not support direct reloading [#564](https://github.com/nbbrd/java-service-util/issues/564)
- Add service retrieval by ID  [#317](https://github.com/nbbrd/java-service-util/issues/317)
- Add custom signature of batch method [#322](https://github.com/nbbrd/java-service-util/issues/322)
- Add generation of batch provider [#161](https://github.com/nbbrd/java-service-util/issues/161)
- Add topLevelClassName mustache template variable [#566](https://github.com/nbbrd/java-service-util/issues/566)
- Add support of types representable as String to ServiceId annotation [#325](https://github.com/nbbrd/java-service-util/issues/325)
- Add generation of service delegates from fields and methods [#567](https://github.com/nbbrd/java-service-util/issues/567)
- Add generation of service delegates from enum values [#568](https://github.com/nbbrd/java-service-util/issues/568)

### Changed

- Modify annotations retention to CLASS to enable new features [#561](https://github.com/nbbrd/java-service-util/issues/561)

### Fixed

- Fix duplicates in META-INF services files [#569](https://github.com/nbbrd/java-service-util/issues/569)

## [2.0.0] - 2026-04-02

This major release simplifies usage by removing deprecated properties and features.
It also introduces a builder pattern for the loader, enabling greater flexibility in configuration and supporting future enhancements.

### Changed

- Migrate OSSRH to Central Portal
- Remove `singleton` property to avoid class loading issues
- Remove `noFallback` property (use `SuppressWarnings` annotation instead)
- Remove `batch` and `batchName` properties (use `batchType` property instead)
- Remove `wrapper` property (will be replaced by a dedicated annotation in the future)
- Remove `preprocessing` property (use annotation-based preprocessing instead)
- Remove `mutability` property
- Remove `backend` and `cleaner` properties (use builder pattern instead)
- Remove internal caching since default backend does it already
- Replace loader constructor with a builder pattern to allow more flexibility

## [1.9.0] - 2024-02-06

### Added

- Add mustache templating in loader and batch names [#320](https://github.com/nbbrd/java-service-util/issues/320)
- Add explicit declaration of batch class [#216](https://github.com/nbbrd/java-service-util/issues/216)

### Changed

- Replace noFallback property with SuppressWarnings annotation [#321](https://github.com/nbbrd/java-service-util/issues/321)

## [1.8.0] - 2024-01-31

### Added

- Add regex pattern to ServiceId annotation [#253](https://github.com/nbbrd/java-service-util/issues/253)

### Fixed

- Fix missing checks on annotations ServiceId, ServiceFilter and ServiceSorter [#245](https://github.com/nbbrd/java-service-util/issues/245)

## [1.7.0] - 2023-06-26

### Added

- Add ServiceId annotation [#244](https://github.com/nbbrd/java-service-util/issues/244)

### Changed

- Improve tests, documentation and error reporting

## [1.6.1] - 2023-04-13

### Changed

- Order providers in ClassPath to simplify debugging [#218](https://github.com/nbbrd/java-service-util/issues/218)
- Validate providers in ClassPath to raise problems at compile time instead of runtime [#219](https://github.com/nbbrd/java-service-util/issues/219)
- Replace antlr4 with javaparser to handle module-info content

### Fixed

- Fix parsing of imports that end with asterisk [#223](https://github.com/nbbrd/java-service-util/issues/223)

## [1.6.0] - 2023-03-23

### Added

- Add property to disable warning on missing fallback [#208](https://github.com/nbbrd/java-service-util/issues/208)

### Fixed

- Fix batch reloading [#129](https://github.com/nbbrd/java-service-util/issues/129)

## [1.5.3] - 2023-03-21

### Changed

- Improve error messages on missing directives in module-info [#205](https://github.com/nbbrd/java-service-util/issues/205)
- Reduce verbosity of logging [#209](https://github.com/nbbrd/java-service-util/issues/209)

## [1.5.2] - 2022-10-28

### Fixed

- Fix dependency inheritance in BOM

## [1.5.1] - 2022-03-31

### Fixed

- Fix code generation on nested types

## [1.5.0] - 2022-03-30

### Added

- Add Maven BOM [#125](https://github.com/nbbrd/java-service-util/issues/125)
- Add batch loading of providers [#33](https://github.com/nbbrd/java-service-util/issues/33)

### Fixed

- Fix multi round processing of ServiceProvider

## [1.4.0] - 2021-05-20

### Added

- Add custom service loader [#74](https://github.com/nbbrd/java-service-util/issues/74)

### Fixed

- Fix possible collision in shadedPattern

## [1.3.2] - 2021-03-19

### Changed

- Migration to Maven-Central
- **Breaking change**: Maven groupId is now `com.github.nbbrd.java-service-util`

## [1.3.0] - 2020-03-30

### Added

- Added `@ServiceDefinition#wrapper` as basic preprocessing mapper

## [1.2.1] - 2019-10-18

### Fixed

- Fixed NPE in `ClassPathRegistry#getRelativeName(Name)` with some JDK

## [1.2.0] - 2019-10-16

### Added

- Added examples
- Added `load()` shortcut for local immutable instance
- Added `reset()` method alongside `reload()` method
- Added `ServiceFilter` and `ServiceSorter` annotations to simplify preprocessor
- Improved checks at compile time

## [1.1.0] - 2019-08-27

### Added

- Added `ServiceDefinition` annotation & processor to generate specialized service loader
- Added detection of implicit service type

### Changed

- Set processor as a shaded jar to minimize dependencies

### Fixed

- Fixed _"supported source version"_ warning
- Fixed detection of static `provider()` method

## [1.0.2] - 2019-08-13

### Fixed

- Fixed detection of services with generic parameters

## [1.0.1] - 2019-08-08

### Fixed

- Fixed providers binary names in classpath service files

## [1.0.0] - 2019-08-08

### Added

- Initial release

[Unreleased]: https://github.com/nbbrd/java-service-util/compare/v2.1.0...HEAD
[2.1.0]: https://github.com/nbbrd/java-service-util/compare/v2.0.0...v2.1.0
[2.0.0]: https://github.com/nbbrd/java-service-util/compare/v1.9.0...v2.0.0
[1.9.0]: https://github.com/nbbrd/java-service-util/compare/v1.8.0...v1.9.0
[1.8.0]: https://github.com/nbbrd/java-service-util/compare/v1.7.0...v1.8.0
[1.7.0]: https://github.com/nbbrd/java-service-util/compare/v1.6.1...v1.7.0
[1.6.1]: https://github.com/nbbrd/java-service-util/compare/v1.6.0...v1.6.1
[1.6.0]: https://github.com/nbbrd/java-service-util/compare/v1.5.3...v1.6.0
[1.5.3]: https://github.com/nbbrd/java-service-util/compare/v1.5.2...v1.5.3
[1.5.2]: https://github.com/nbbrd/java-service-util/compare/v1.5.1...v1.5.2
[1.5.1]: https://github.com/nbbrd/java-service-util/compare/v1.5.0...v1.5.1
[1.5.0]: https://github.com/nbbrd/java-service-util/compare/v1.4.0...v1.5.0
[1.4.0]: https://github.com/nbbrd/java-service-util/compare/v1.3.2...v1.4.0
[1.3.2]: https://github.com/nbbrd/java-service-util/compare/v1.3.0...v1.3.2
[1.3.0]: https://github.com/nbbrd/java-service-util/compare/v1.2.1...v1.3.0
[1.2.1]: https://github.com/nbbrd/java-service-util/compare/v1.2.0...v1.2.1
[1.2.0]: https://github.com/nbbrd/java-service-util/compare/v1.1.0...v1.2.0
[1.1.0]: https://github.com/nbbrd/java-service-util/compare/v1.0.2...v1.1.0
[1.0.2]: https://github.com/nbbrd/java-service-util/compare/v1.0.1...v1.0.2
[1.0.1]: https://github.com/nbbrd/java-service-util/compare/v1.0.0...v1.0.1
[1.0.0]: https://github.com/nbbrd/java-service-util/releases/tag/v1.0.0
