package com.mqgateway.webapi

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.spi.LoggingEvent
import io.micronaut.core.annotation.Nullable
import io.micronaut.core.convert.ArgumentConversionContext
import io.micronaut.core.convert.value.MutableConvertibleValues
import io.micronaut.http.MediaType
import io.micronaut.websocket.CloseReason
import io.micronaut.websocket.WebSocketSession
import java.time.Instant
import java.util.concurrent.CompletableFuture
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import org.reactivestreams.Publisher
import spock.lang.Specification
import spock.lang.Subject
import spock.lang.Timeout

class LogsWebSocketPublisherTest extends Specification {

  private WebSocketBroadcasterStub webSocketBroadcasterStub = new WebSocketBroadcasterStub()

  @Subject
  LogsWebSocketPublisher publisher = new LogsWebSocketPublisher(webSocketBroadcasterStub)

  def "should broadcast WebSocket message on LogEvent"() {
    given:
    def loggingEvent = loggingEvent("Log message 123", Instant.now().toEpochMilli(), Level.INFO, "com.mqgateway.some.logger.name")

    when:
    publisher.onLogEvent(loggingEvent)

    then:
    def expectedLog = new GatewayLogsServerWebSocket.Log(loggingEvent.message, loggingEvent.timeStamp, loggingEvent.level.toString(), loggingEvent.loggerName)
    webSocketBroadcasterStub.publishedMessages == [
      new GatewayLogsServerWebSocket.LogMessage(expectedLog)
    ]
  }

  def "should only keep 1000 log events and delete oldest when more then that has been logged"() {
    given:
    def nowInMillis = Instant.now().toEpochMilli()
    def loggingEvents = (1..1200).collect {
      loggingEvent("Some message $it", nowInMillis + it, Level.INFO, "com.mqgateway.some.test")
    }
    def sessionStub = new WebSocketSessionStub()

    when:
    loggingEvents.each { publisher.onLogEvent(it) }
    publisher.sendLastLogs(sessionStub)

    then:
    sessionStub.publishedMessages == [
      new GatewayLogsServerWebSocket.InitialLogsMessage(
        loggingEvents.subList(200, 1200).collect {
          new GatewayLogsServerWebSocket.Log(it.message, it.timeStamp, it.level.toString(), it.loggerName)
        })
    ]
  }

  def "should not change already sent last logs when another log event is published"() {
    given:
    def nowInMillis = Instant.now().toEpochMilli()
    def firstEvent = loggingEvent("First message", nowInMillis, Level.INFO, "com.mqgateway.some.test")
    def secondEvent = loggingEvent("Second message", nowInMillis + 1, Level.INFO, "com.mqgateway.some.test")
    def sessionStub = new WebSocketSessionStub()
    publisher.onLogEvent(firstEvent)
    publisher.sendLastLogs(sessionStub)

    when:
    publisher.onLogEvent(secondEvent)

    then:
    sessionStub.publishedMessages == [
      new GatewayLogsServerWebSocket.InitialLogsMessage([
        new GatewayLogsServerWebSocket.Log(firstEvent.message, firstEvent.timeStamp, firstEvent.level.toString(), firstEvent.loggerName)
      ])
    ]
  }

  @Timeout(120)
  def "should send consistent last logs while log events are published by another thread"() {
    given: "a thread publishing log events with consecutive numbers as timestamps"
    def concurrentlyUsedPublisher = new LogsWebSocketPublisher(new DiscardingWebSocketBroadcasterStub())
    def publishedEvents = new AtomicLong()
    def keepPublishing = new AtomicBoolean(true)
    def publishing = CompletableFuture.runAsync {
      while (keepPublishing.get()) {
        concurrentlyUsedPublisher.onLogEvent(loggingEvent("Some message", publishedEvents.incrementAndGet(), Level.INFO, "com.mqgateway.some.test"))
      }
    }

    when: "last logs are sent and read over and over, like the WebSocket session does when it serializes them"
    def sentLastLogs = 0
    def inconsistentLastLogs = 0
    while (!publishing.done && (sentLastLogs < 1000 || publishedEvents.get() < 100_000)) {
      def sessionStub = new WebSocketSessionStub()
      concurrentlyUsedPublisher.sendLastLogs(sessionStub)
      List<Long> timestamps = sessionStub.publishedMessages.first().message.collect { it.time }
      if (timestamps.size() > 1000 || !areConsecutive(timestamps)) {
        inconsistentLastLogs++
      }
      sentLastLogs++
    }

    then:
    !publishing.done
    inconsistentLastLogs == 0

    cleanup:
    keepPublishing.set(false)
    publishing.join()
  }

  private static boolean areConsecutive(List<Long> numbers) {
    return numbers.collate(2, 1, false).every { previous, next -> next == previous + 1 }
  }

  private static LoggingEvent loggingEvent(String message, long timestamp, Level level, String loggerName) {
    def loggingEvent = new LoggingEvent()
    loggingEvent.message = message
    loggingEvent.timeStamp = timestamp
    loggingEvent.level = level
    loggingEvent.loggerName = loggerName
    return loggingEvent
  }
}

class DiscardingWebSocketBroadcasterStub extends WebSocketBroadcasterStub {

  @Override
  <T> void broadcastSync(T message) {
  }
}

class WebSocketSessionStub implements WebSocketSession {

  List publishedMessages = new ArrayList()

  @Override
  String getId() {
    return null
  }

  @Override
  MutableConvertibleValues<Object> getAttributes() {
    return null
  }

  @Override
  boolean isOpen() {
    return false
  }

  @Override
  boolean isWritable() {
    return false
  }

  @Override
  boolean isSecure() {
    return false
  }

  @Override
  Set<? extends WebSocketSession> getOpenSessions() {
    return null
  }

  @Override
  URI getRequestURI() {
    return null
  }

  @Override
  String getProtocolVersion() {
    return null
  }

  @Override
  <T> Publisher<T> send(T message, MediaType mediaType) {
    return null
  }

  @Override
  <T> CompletableFuture<T> sendAsync(T message, MediaType mediaType) {
    publishedMessages.add(message)

    def future = new CompletableFuture<T>()
    future.complete(message)
    return future
  }

  @Override
  void close() {

  }

  @Override
  void close(CloseReason closeReason) {

  }

  @Override
  MutableConvertibleValues<Object> put(CharSequence key, @Nullable Object value) {
    return null
  }

  @Override
  MutableConvertibleValues<Object> remove(CharSequence key) {
    return null
  }

  @Override
  MutableConvertibleValues<Object> clear() {
    return null
  }

  @Override
  Set<String> names() {
    return null
  }

  @Override
  Collection<Object> values() {
    return null
  }

  @Override
  <T> Optional<T> get(CharSequence name, ArgumentConversionContext<T> conversionContext) {
    return null
  }
}
