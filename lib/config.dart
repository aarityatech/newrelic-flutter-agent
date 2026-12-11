/*
 * Copyright (c) 2022-present New Relic Corporation. All rights reserved.
 * SPDX-License-Identifier: Apache-2.0
 */

import 'package:newrelic_mobile/loglevel.dart';

class Config {
  final String accessToken;
  final bool analyticsEventEnabled;
  final bool crashReportingEnabled;
  final bool interactionTracingEnabled;
  final bool networkRequestEnabled;
  final bool networkErrorRequestEnabled;
  final bool httpResponseBodyCaptureEnabled;
  final bool loggingEnabled;
  final bool webViewInstrumentation;

  /// iOS only: when false, the agent doesn't swizzle NSURLSession, so it
  /// stops recording URLSession requests. Requests reported through
  /// `noticeHttpTransaction` are unaffected.
  final bool nsUrlSessionInstrumentationEnabled;

  /// Android only: when set, MobileRequest and MobileRequestError events are
  /// kept only for these domains and their subdomains, including requests
  /// reported through `noticeHttpTransaction`. Null keeps every domain.
  final List<String>? reportedNetworkRequestDomains;
  final bool printStatementAsEventsEnabled;
  final bool httpInstrumentationEnabled;
  final bool fedRampEnabled;
  final bool offlineStorageEnabled;
  final bool backgroundReportingEnabled;
  final bool newEventSystemEnabled;
  final bool distributedTracingEnabled;
  final String collectorAddress;
  final String crashCollectorAddress;
  final LogLevel logLevel;

  Config(
      {required this.accessToken,
      this.analyticsEventEnabled = true,
      this.crashReportingEnabled = true,
      this.httpResponseBodyCaptureEnabled = true,
      this.interactionTracingEnabled = true,
      this.loggingEnabled = true,
      this.networkErrorRequestEnabled = true,
      this.networkRequestEnabled = true,
      this.webViewInstrumentation = true,
      this.nsUrlSessionInstrumentationEnabled = true,
      this.reportedNetworkRequestDomains,
      this.printStatementAsEventsEnabled = true,
      this.httpInstrumentationEnabled = true,
      this.fedRampEnabled = false,
      this.offlineStorageEnabled = true,
      this.backgroundReportingEnabled = false,
      this.distributedTracingEnabled = true,
      this.newEventSystemEnabled = false,
      this.collectorAddress = "",
      this.crashCollectorAddress = "",
      this.logLevel = LogLevel.WARN});
}
