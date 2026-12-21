package com.mqgateway.core.hardware.raspberrypi

import com.mqgateway.core.io.BinaryState

object BinaryStateConverter {
  fun fromBoolean(value: Boolean): BinaryState = if (value) BinaryState.HIGH else BinaryState.LOW

  fun toBoolean(binaryState: BinaryState): Boolean = binaryState == BinaryState.HIGH
}
