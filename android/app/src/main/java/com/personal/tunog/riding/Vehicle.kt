package com.personal.tunog.riding

/** What you drive, so that directions use the roads it's allowed on. */
enum class Vehicle(val title: String, val about: String, /** Valhalla's name for it. */ val costing: String) {
    SmallBike("Motorbike under 400cc", "Keeps off expressways", "motor_scooter"),
    BigBike("Motorbike, 400cc or more", "Can use expressways", "motorcycle"),
    Car("Car", "Can use expressways", "auto");

    companion object {
        fun of(name: String?): Vehicle? = entries.firstOrNull { it.name == name }
    }
}
