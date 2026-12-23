package com.fitdecoded.india.domain

import java.util.Locale
import kotlin.math.roundToInt

/**
 * Pure Kotlin unit conversions for Metric (kg, cm, ml, km) and Imperial (lb, in/ft, fl oz, mi).
 * Database values are always stored canonically in metric; this handles UI display and parsing.
 */
object Units {
    private const val KG_TO_LB = 2.20462262185
    private const val CM_TO_IN = 0.3937007874
    private const val ML_TO_OZ = 0.0338140227
    private const val KM_TO_MI = 0.6213711922

    fun isImperial(units: String?) = units == "imperial"

    fun kgToDisplay(kg: Double, units: String?): Double = if (isImperial(units)) kg * KG_TO_LB else kg
    fun displayToKg(v: Double, units: String?): Double = if (isImperial(units)) v / KG_TO_LB else v

    fun cmToDisplay(cm: Double, units: String?): Double = if (isImperial(units)) cm * CM_TO_IN else cm
    fun displayToCm(v: Double, units: String?): Double = if (isImperial(units)) v / CM_TO_IN else v

    fun mlToDisplay(ml: Int, units: String?): Double = if (isImperial(units)) ml * ML_TO_OZ else ml.toDouble()
    fun displayToMl(v: Double, units: String?): Double = if (isImperial(units)) v / ML_TO_OZ else v
    fun kmToDisplay(km: Double, units: String?): Double = if (isImperial(units)) km * KM_TO_MI else km
    fun displayToKm(v: Double, units: String?): Double = if (isImperial(units)) v / KM_TO_MI else v

    fun weightUnit(units: String?) = if (isImperial(units)) "lb" else "kg"
    fun lengthUnit(units: String?) = if (isImperial(units)) "in" else "cm"
    fun waterUnit(units: String?) = if (isImperial(units)) "fl oz" else "ml"
    fun distanceUnit(units: String?) = if (isImperial(units)) "mi" else "km"

    fun fmtWeight(kg: Double, units: String?, withUnit: Boolean = true): String {
        val v = String.format(Locale.US, "%.1f", kgToDisplay(kg, units))
        return if (withUnit) "$v ${weightUnit(units)}" else v
    }

    fun fmtSignedWeight(deltaKg: Double, units: String?): String {
        val d = kgToDisplay(deltaKg, units)
        val sign = if (d > 0.0) "+" else ""
        return "$sign${String.format(Locale.US, "%.1f", d)} ${weightUnit(units)}"
    }

    fun fmtHeight(cm: Double, units: String?): String {
        if (!isImperial(units)) return "${cm.roundToInt()} cm"
        val totalIn = (cm * CM_TO_IN).roundToInt()
        return "${totalIn / 12}'${totalIn % 12}\""
    }

    fun fmtCircumference(cm: Double, units: String?, withUnit: Boolean = true): String {
        val v = String.format(Locale.US, "%.1f", cmToDisplay(cm, units))
        return if (withUnit) "$v ${lengthUnit(units)}" else v
    }

    fun fmtWater(ml: Int, units: String?, withUnit: Boolean = true): String {
        val v = String.format(Locale.getDefault(), "%,d", if (isImperial(units)) mlToDisplay(ml, units).roundToInt() else ml) // 2,650 ml
        return if (withUnit) "$v ${waterUnit(units)}" else v
    }

    fun fmtDistance(km: Double, units: String?, withUnit: Boolean = true): String {
        val v = String.format(Locale.US, "%.1f", kmToDisplay(km, units))
        return if (withUnit) "$v ${distanceUnit(units)}" else v
    }
}
