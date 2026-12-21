package com.mqgateway.webapi

import io.micronaut.context.ApplicationContext
import io.micronaut.context.event.ApplicationEventListener
import io.micronaut.context.event.StartupEvent
import io.micronaut.core.order.Ordered
import io.micronaut.runtime.context.scope.refresh.RefreshEvent
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import spock.lang.Specification
import spock.lang.Timeout

@Timeout(30)
class WebSocketLogAppenderTest extends Specification {

  def "should keep log lines written by a startup listener which runs before every other startup listener"() {
    given:
    def earliestStartupListener = new LoggingStartupListener()

    when:
    ApplicationContext context = ApplicationContext.builder()
      .environments("test")
      .properties(["gateway.mqtt.enabled": "false"])
      .singletons(earliestStartupListener)
      .start()

    then:
    lastLogMessages(context).contains(LoggingStartupListener.MESSAGE)

    cleanup:
    context?.close()
  }

  def "should keep collecting logs when logging configuration is reloaded"() {
    given: "log levels set with properties, which makes Micronaut reset Logback on startup and on every refresh"
    def earliestStartupListener = new LoggingStartupListener()
    ApplicationContext context = ApplicationContext.builder()
      .environments("test")
      .properties(["gateway.mqtt.enabled": "false", "logger.levels.com.mqgateway": "DEBUG"])
      .singletons(earliestStartupListener)
      .start()

    when:
    context.publishEvent(new RefreshEvent())
    LoggingStartupListener.LOGGER.info("Logged after logging configuration reload")

    then:
    lastLogMessages(context).containsAll([LoggingStartupListener.MESSAGE, "Logged after logging configuration reload"])

    cleanup:
    context?.close()
  }

  def "should stop collecting logs when application context is closed"() {
    given:
    ApplicationContext context = ApplicationContext.builder()
      .environments("test")
      .properties(["gateway.mqtt.enabled": "false"])
      .start()
    def publisher = context.getBean(LogsWebSocketPublisher)
    def appender = context.getBean(WebSocketLogAppender)

    when:
    context.close()
    LoggingStartupListener.LOGGER.info("Logged after context has been closed")

    then:
    !appender.isStarted()
    !mqGatewayLogger().isAttached(appender)
    !lastLogMessages(publisher).contains("Logged after context has been closed")
  }

  private static List<String> lastLogMessages(ApplicationContext context) {
    return lastLogMessages(context.getBean(LogsWebSocketPublisher))
  }

  private static List<String> lastLogMessages(LogsWebSocketPublisher publisher) {
    def session = new WebSocketSessionStub()
    publisher.sendLastLogs(session)
    def initialLogsMessage = session.publishedMessages.first() as GatewayLogsServerWebSocket.InitialLogsMessage
    return initialLogsMessage.message.collect { it.message }
  }

  private static ch.qos.logback.classic.Logger mqGatewayLogger() {
    return LoggerFactory.getLogger(WebSocketLogAppender.MQGATEWAY_LOGGER_NAME) as ch.qos.logback.classic.Logger
  }
}

/**
 * Runs before any other StartupEvent listener, so its log line is collected only when
 * the appender is attached before StartupEvent is published.
 */
class LoggingStartupListener implements ApplicationEventListener<StartupEvent>, Ordered {

  static final Logger LOGGER = LoggerFactory.getLogger("com.mqgateway.webapi.LoggingStartupListener")
  static final String MESSAGE = "Logged by the earliest startup listener"

  @Override
  void onApplicationEvent(StartupEvent event) {
    LOGGER.info(MESSAGE)
  }

  @Override
  int getOrder() {
    return HIGHEST_PRECEDENCE
  }
}
