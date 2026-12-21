package com.mqgateway.core.device.unigateway

import com.mqgateway.core.device.Device
import com.mqgateway.core.device.DeviceFactory
import com.mqgateway.core.device.DeviceType
import com.mqgateway.core.gatewayconfig.DeviceConfiguration
import com.mqgateway.core.utils.SystemInfoProvider
import java.time.Duration

class UniGatewayDeviceFactory(
  private val systemInfoProvider: SystemInfoProvider,
) : DeviceFactory<UniGatewayDevice> {
  override fun deviceType(): DeviceType = DeviceType.UNIGATEWAY

  override fun create(
    deviceConfiguration: DeviceConfiguration,
    devices: Set<Device>,
  ): UniGatewayDevice =
    UniGatewayDevice(
      deviceConfiguration.id,
      deviceConfiguration.name,
      Duration.ofSeconds(30),
      systemInfoProvider,
      deviceConfiguration.config,
    )
}
