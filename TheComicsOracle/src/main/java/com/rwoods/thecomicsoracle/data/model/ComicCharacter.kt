package com.rwoods.thecomicsoracle.data.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.squareup.moshi.Json
import kotlinx.serialization.Serializable

@Serializable
@Entity
data class ComicCharacter(
    @PrimaryKey val id: Int = 0,

    @ColumnInfo(name = "name")
    var name: String? = null,

    @ColumnInfo(name = "gender")
    var gender: String? = null,

    @Json(name = "image")
    @ColumnInfo(name = "image")
    var image: Image? = null,

    @ColumnInfo(name = "deck")
    var deck: String? = null,

    @ColumnInfo(name = "description")
    var description: String? = null
)
