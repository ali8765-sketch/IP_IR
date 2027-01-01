package com.v2ray.ang.dto

import java.io.Serializable

/** Chapar: the country code websites see ("IR"), null when it could not be found (D-080). */
data class ExitCountry(val code: String?) : Serializable
