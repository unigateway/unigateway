package com.mqgateway.core.device.shutter

import com.mqgateway.core.device.DataType.ENUM
import com.mqgateway.core.device.DataType.INTEGER
import com.mqgateway.core.device.DataUnit.PERCENT
import com.mqgateway.core.device.Device
import com.mqgateway.core.device.DeviceProperty
import com.mqgateway.core.device.DevicePropertyType.POSITION
import com.mqgateway.core.device.DevicePropertyType.STATE
import com.mqgateway.core.device.DeviceType
import com.mqgateway.core.device.relay.RelayDevice
import com.mqgateway.core.device.relay.RelayDevice.RelayState
import com.mqgateway.core.device.switchbutton.SwitchButtonDevice
import io.github.oshai.kotlinlogging.KotlinLogging
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.Timer
import java.util.TimerTask
import kotlin.concurrent.schedule
import kotlin.math.absoluteValue
import kotlin.math.max
import kotlin.math.min

private val LOGGER = KotlinLogging.logger {}

class ShutterDevice(
  id: String,
  name: String,
  private val stopRelay: RelayDevice,
  private val upDownRelay: RelayDevice,
  private val fullOpenTimeMs: Long,
  private val fullCloseTimeMs: Long,
  private val upButton: SwitchButtonDevice?,
  private val downButton: SwitchButtonDevice?,
  config: Map<String, String> = emptyMap(),
) : Device(
    id,
    name,
    DeviceType.SHUTTER,
    setOf(
      DeviceProperty(POSITION, INTEGER, "0:100", settable = true, retained = true, unit = PERCENT),
      DeviceProperty(STATE, ENUM, "OPEN,CLOSE,STOP", retained = true, settable = true),
    ),
    config,
  ) {
  private var currentPosition: Int? = null
    private set(value) {
      field = value
      value?.let {
        notify(POSITION, it)
      }
    }
  private var moveStartTime: Instant? = null
  private var state: State = State.UNKNOWN
    private set(value) {
      field = value
      notify(STATE, value.name)
    }

  private var stoppingTimer = Timer("ShutterMove_$id", false)
  private var scheduledStopTimerTask: TimerTask? = null
  private var clock = Clock.systemDefaultZone()

  override fun initProperty(
    propertyId: String,
    value: String,
  ) {
    if (propertyId != POSITION.toString()) {
      LOGGER.warn { "Trying to initialize unsupported property '$id.$propertyId'" }
      return
    }
    LOGGER.info { "Initializing shutter '$id.$propertyId' with value '$value'" }
    currentPosition = value.toInt()
    state = currentState(currentPosition!!)
  }

  override fun initDevice() {
    super.initDevice()
    stopRelay.init(false)
    upDownRelay.init(false)
    if (currentPosition == null) {
      LOGGER.warn { "Shutter position is unknown. It will be initialized now by closing the shutter." }
      initializeCurrentPositionToClosed()
    }
    upButton?.addListener { _, _, value ->
      if (value == SwitchButtonDevice.PRESSED_STATE_VALUE) {
        onUpButtonPressed()
      }
    }
    downButton?.addListener { _, _, value ->
      if (value == SwitchButtonDevice.PRESSED_STATE_VALUE) {
        onDownButtonPressed()
      }
    }
  }

  private fun onUpButtonPressed() {
    if (state == State.CLOSING) {
      change(STATE.toString(), Command.STOP.name)
    } else {
      change(STATE.toString(), Command.OPEN.name)
    }
  }

  private fun onDownButtonPressed() {
    if (state == State.OPENING) {
      change(STATE.toString(), Command.STOP.name)
    } else {
      change(STATE.toString(), Command.CLOSE.name)
    }
  }

  private fun initializeCurrentPositionToClosed() {
    goDown()
    stoppingTimer.schedule(fullCloseTimeMs) {
      stop(POSITION_CLOSED)
    }
  }

  override fun change(
    propertyId: String,
    newValue: String,
  ) {
    if (currentPosition == null) {
      LOGGER.warn {
        "Current position in device $id is unknown. It is currently in state '$state'. " +
          "It is assumed that initialization is running, so this command will be ignored."
      }
      return
    }

    val actualCurrentPosition = calculateActualCurrentPosition()
    if (currentPosition != actualCurrentPosition) {
      LOGGER.debug { "New CurrentPosition found $actualCurrentPosition. Previous was $currentPosition." }
      currentPosition = actualCurrentPosition
    }

    val targetPosition: Int? = calculateTargetPosition(propertyId, newValue)
    if (targetPosition == null) {
      LOGGER.error { "Could not calculate target position for device $id (propertyId=$propertyId, newValue=$newValue)" }
      return
    }

    val requiredMove = calculateRequiredMove(currentPosition!!, targetPosition)
    LOGGER.info { "Calculated move for shutter $id to position $targetPosition ($requiredMove)" }

    scheduledStopTimerTask?.cancel()
    if (requiredMove.direction == Direction.UP) {
      goUp()
    } else if (requiredMove.direction == Direction.DOWN) {
      goDown()
    } else {
      stop(targetPosition)
      return
    }

    scheduledStopTimerTask =
      stoppingTimer.schedule(requiredMove.time.toMillis()) {
        LOGGER.info { "Stopping shutter $id after move" }
        stop(targetPosition)
      }
  }

  private fun calculateRequiredMove(
    currentPosition: Int,
    targetPosition: Int,
  ): Move {
    val positionDifferenceToMove = targetPosition - currentPosition
    val requiredDirection =
      when {
        positionDifferenceToMove > 0 -> Direction.UP
        positionDifferenceToMove < 0 -> Direction.DOWN
        else -> Direction.STAY
      }
    val goUpOrDownTimeMs =
      when (requiredDirection) {
        Direction.UP -> fullOpenTimeMs
        Direction.DOWN -> fullCloseTimeMs
        Direction.STAY -> 0
      }

    val timeMs =
      if (requiredDirection != Direction.STAY && (targetPosition == POSITION_OPEN || targetPosition == POSITION_CLOSED)) {
        goUpOrDownTimeMs
      } else {
        (goUpOrDownTimeMs * (positionDifferenceToMove.absoluteValue.toFloat() / 100)).toLong()
      }

    return Move(requiredDirection, Duration.ofMillis(timeMs))
  }

  private fun calculateTargetPosition(
    propertyId: String,
    newValue: String,
  ): Int? =
    when (propertyId) {
      STATE.toString() -> {
        when (newValue) {
          Command.OPEN.name -> POSITION_OPEN
          Command.CLOSE.name -> POSITION_CLOSED
          Command.STOP.name -> currentPosition
          else -> null
        }
      }

      POSITION.toString() -> {
        newValue.toIntOrNull()
      }

      else -> {
        LOGGER.warn { "Trying to change unsupported property '$id.$propertyId'" }
        null
      }
    }

  private fun calculateActualCurrentPosition(): Int =
    when (state) {
      State.OPEN -> {
        currentPosition!!
      }

      State.CLOSED -> {
        currentPosition!!
      }

      State.OPENING -> {
        val moveTimeMs = Duration.between(moveStartTime, Instant.now(clock)).toMillis()
        val percentageMoved: Int = ((moveTimeMs.toFloat() / fullOpenTimeMs) * 100).toInt()
        min(currentPosition!! + percentageMoved, 100)
      }

      State.CLOSING -> {
        val moveTimeMs = Duration.between(moveStartTime, Instant.now(clock)).toMillis()
        val percentageMoved: Int = ((moveTimeMs.toFloat() / fullCloseTimeMs) * 100).toInt()
        max(currentPosition!! - percentageMoved, 0)
      }

      State.UNKNOWN -> {
        throw IllegalStateException("Shutter $id is in state: $state which is unexpected. Unable to continue.")
      }
    }

  private fun goDown() {
    upDownRelay.changeState(RelayState.OPEN)
    stopRelay.changeState(RelayState.CLOSED)
    moveStartTime = Instant.now(clock)
    state = State.CLOSING
  }

  private fun goUp() {
    upDownRelay.changeState(RelayState.CLOSED)
    stopRelay.changeState(RelayState.CLOSED)
    moveStartTime = Instant.now(clock)
    state = State.OPENING
  }

  private fun stop(newPosition: Int) {
    stopRelay.changeState(RelayState.OPEN)
    upDownRelay.changeState(RelayState.OPEN)
    moveStartTime = null
    currentPosition = newPosition
    state = currentState(currentPosition!!)
  }

  private fun currentState(currentPosition: Int): State =
    if (currentPosition == POSITION_CLOSED) {
      State.CLOSED
    } else {
      State.OPEN
    }

  fun setStoppingTimerForTests(timer: Timer) {
    this.stoppingTimer = timer
  }

  fun setClockForTests(clock: Clock) {
    this.clock = clock
  }

  companion object {
    const val POSITION_CLOSED = 0
    const val POSITION_OPEN = 100
    const val UP_BUTTON_REFERENCE_NAME = "upButton"
    const val DOWN_BUTTON_REFERENCE_NAME = "downButton"
  }

  enum class Command {
    OPEN,
    CLOSE,
    STOP,
  }

  enum class State {
    OPENING,
    CLOSING,
    OPEN,
    CLOSED,
    UNKNOWN,
  }

  data class Move(
    val direction: Direction,
    val time: Duration,
  )

  enum class Direction {
    UP,
    DOWN,
    STAY,
  }
}
