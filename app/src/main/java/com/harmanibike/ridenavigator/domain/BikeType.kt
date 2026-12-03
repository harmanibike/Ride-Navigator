package com.harmanibike.ridenavigator.domain

enum class BikeType(val displayName: String, val description: String) {
    MTB("MTB", "Jalur tanah dan trail yang diizinkan"),
    ROAD("Road Bike", "Jalan beraspal"),
    GRAVEL("Gravel", "Aspal dan kerikil"),
    CITY("City Bike", "Jalan perkotaan dan jalur sepeda"),
    TOURING("Touring", "Perjalanan jarak jauh"),
    FOLDING("Folding Bike", "Rute praktis dan fleksibel")
}
