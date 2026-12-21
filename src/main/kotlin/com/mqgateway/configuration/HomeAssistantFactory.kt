package com.mqgateway.configuration

import com.fasterxml.jackson.databind.ObjectMapper
import com.mqgateway.core.device.DeviceRegistry
import com.mqgateway.core.gatewayconfig.homeassistant.HomeAssistantConfigurer
import com.mqgateway.core.gatewayconfig.homeassistant.HomeAssistantConverter
import com.mqgateway.core.gatewayconfig.homeassistant.HomeAssistantPublisher
import com.mqgateway.homie.HomieDevice
import com.mqgateway.homie.mqtt.MqttClientFactory
import io.micronaut.context.annotation.Factory
import io.micronaut.context.annotation.Requirements
import io.micronaut.context.annotation.Requires
import jakarta.inject.Named
import jakarta.inject.Singleton

@Factory
@Requirements(
  Requires(property = "gateway.mqtt.enabled", value = "true"),
  Requires(property = "homeassistant.enabled", value = "true"),
)
internal class HomeAssistantFactory {
  @Singleton
  fun homeAssistantConverter(gatewayApplicationProperties: GatewayApplicationProperties): HomeAssistantConverter =
    HomeAssistantConverter(gatewayApplicationProperties.appVersion)

  @Singleton
  fun homeAssistantPublisher(
    @Named("jsonObjectMapper") objectMapper: ObjectMapper,
  ): HomeAssistantPublisher = HomeAssistantPublisher(objectMapper)

  @Singleton
  fun homeAssistantConfigurer(
    properties: HomeAssistantProperties,
    converter: HomeAssistantConverter,
    publisher: HomeAssistantPublisher,
    mqttClientFactory: MqttClientFactory,
  ): HomeAssistantConfigurer = HomeAssistantConfigurer(properties, converter, publisher, mqttClientFactory)

  @Singleton
  fun homeAssistantMqttListener(
    homeAssistantConfigurer: HomeAssistantConfigurer,
    deviceRegistry: DeviceRegistry,
  ): HomieDevice.MqttConnectionListener =
    object : HomieDevice.MqttConnectionListener {
      override fun onConnected() {
        homeAssistantConfigurer.sendHomeAssistantConfiguration(deviceRegistry)
      }

      override fun onDisconnect() {}
    }
}
