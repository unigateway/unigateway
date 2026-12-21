package com.mqgateway.core.hardware.simulated

import com.mqgateway.configuration.HardwareInterfaceFactory
import kotlin.reflect.KClass

class SimulatedHardwareFactory(
  private val platformConfiguration: Map<String, *>,
) : HardwareInterfaceFactory<SimulatedConnector> {
  override fun hardwareInputOutputProvider(): SimulatedInputOutputProvider =
    SimulatedInputOutputProvider(SimulatedPlatformConfigurationFactory().create(platformConfiguration))

  override fun hardwareConnectorFactory(): SimulatedConnectorFactory = SimulatedConnectorFactory()

  override fun connectorClass(): KClass<SimulatedConnector> = SimulatedConnector::class
}
