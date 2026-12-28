package be.npmiddenkust.athena

import org.osmdroid.util.GeoPoint

internal fun GeoCoordinate.toGeoPoint(): GeoPoint = GeoPoint(latitude, longitude)

internal fun GeoPoint.toGeoCoordinate(): GeoCoordinate = GeoCoordinate(latitude, longitude)

internal fun List<GeoCoordinate>.toGeoPoints(): List<GeoPoint> = map { it.toGeoPoint() }

internal fun List<GeoPoint>.toGeoCoordinates(): List<GeoCoordinate> = map { it.toGeoCoordinate() }
