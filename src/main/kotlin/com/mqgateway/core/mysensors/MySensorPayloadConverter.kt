package com.mqgateway.core.mysensors

import com.mqgateway.core.io.BinaryState

object MySensorPayloadConverter {
  @JvmStatic
  fun parseFloat(payload: String): Float = payload.toFloat()

  @JvmStatic
  fun parseBinary(payload: String): BinaryState =
    when (payload) {
      "1" -> BinaryState.HIGH
      "0" -> BinaryState.LOW
      else -> throw Exception("Binary payload: '$payload' cannot be parsed to binary state")
    }

  @JvmStatic
  fun serializeFloat(float: Float): String = float.toString()

  @JvmStatic
  fun serializeBinary(binaryState: BinaryState): String =
    when (binaryState) {
      BinaryState.HIGH -> "1"
      BinaryState.LOW -> "0"
    }
}
