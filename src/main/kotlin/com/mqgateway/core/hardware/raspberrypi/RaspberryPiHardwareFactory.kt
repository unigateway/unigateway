package com.mqgateway.core.hardware.raspberrypi

import com.mqgateway.configuration.HardwareInterfaceFactory
import com.mqgateway.core.gatewayconfig.validation.GatewayValidator
import kotlin.reflect.KClass

class RaspberryPiHardwareFactory(
  platformConfiguration: Map<String, *>,
) : HardwareInterfaceFactory<RaspberryPiConnector> {
  private val platformConfiguration = RaspberryPiPlatformConfiguration.create(platformConfiguration)

  override fun hardwareInputOutputProvider(): RaspberryPiInputOutputProvider = RaspberryPiInputOutputProvider(platformConfiguration)

  override fun hardwareConnectorFactory(): RaspberryPiConnectorFactory = RaspberryPiConnectorFactory()

  override fun connectorClass(): KClass<RaspberryPiConnector> = RaspberryPiConnector::class

  override fun configurationValidator(): GatewayValidator = RaspberryPiGatewayValidator()
}
