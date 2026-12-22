package io.groovin.vivid.sample

import io.groovin.vivid.sample.resources.Res
import io.groovin.vivid.sample.resources.photo_01
import io.groovin.vivid.sample.resources.photo_02
import io.groovin.vivid.sample.resources.photo_03
import io.groovin.vivid.sample.resources.photo_04
import io.groovin.vivid.sample.resources.photo_05
import io.groovin.vivid.sample.resources.photo_06
import io.groovin.vivid.sample.resources.photo_07
import io.groovin.vivid.sample.resources.photo_08
import io.groovin.vivid.sample.resources.photo_09
import io.groovin.vivid.sample.resources.photo_10
import io.groovin.vivid.sample.resources.photo_11
import io.groovin.vivid.sample.resources.photo_12
import io.groovin.vivid.sample.resources.photo_13
import io.groovin.vivid.sample.resources.photo_14
import io.groovin.vivid.sample.resources.photo_15
import io.groovin.vivid.sample.resources.photo_16
import io.groovin.vivid.sample.resources.photo_17
import io.groovin.vivid.sample.resources.photo_18
import io.groovin.vivid.sample.resources.photo_19
import io.groovin.vivid.sample.resources.photo_20
import io.groovin.vivid.sample.resources.photo_21
import io.groovin.vivid.sample.resources.photo_22
import io.groovin.vivid.sample.resources.photo_23
import io.groovin.vivid.sample.resources.photo_24
import io.groovin.vivid.sample.resources.photo_25
import io.groovin.vivid.sample.resources.photo_26
import io.groovin.vivid.sample.resources.photo_27
import io.groovin.vivid.sample.resources.photo_28
import io.groovin.vivid.sample.resources.photo_29
import io.groovin.vivid.sample.resources.photo_30
import org.jetbrains.compose.resources.DrawableResource

/** Gallery photos (Unsplash, resized to 480px wide). Credits: sample/shared/PHOTO_CREDITS.md */
internal class Photo(val resource: DrawableResource, val aspectRatio: Float, val author: String)

internal val Photos: List<Photo> = listOf(
    Photo(Res.drawable.photo_01, 480f / 720f, "E+N Photographies"),
    Photo(Res.drawable.photo_02, 480f / 320f, "Alejandro Escamilla"),
    Photo(Res.drawable.photo_03, 480f / 723f, "Rula Sibai"),
    Photo(Res.drawable.photo_04, 480f / 318f, "Johnny Lam"),
    Photo(Res.drawable.photo_05, 480f / 719f, "Marcelo Quinan"),
    Photo(Res.drawable.photo_06, 480f / 319f, "Adam Willoughby-Knox"),
    Photo(Res.drawable.photo_07, 480f / 640f, "Billy Onjea"),
    Photo(Res.drawable.photo_08, 480f / 321f, "jamie mink"),
    Photo(Res.drawable.photo_09, 480f / 720f, "Bertrand Zuchuat"),
    Photo(Res.drawable.photo_10, 480f / 270f, "Mouly Kumar"),
    Photo(Res.drawable.photo_11, 480f / 700f, "Kristian Karlsson"),
    Photo(Res.drawable.photo_12, 480f / 320f, "Tiago Gerken"),
    Photo(Res.drawable.photo_13, 480f / 723f, "Juskteez Vu"),
    Photo(Res.drawable.photo_14, 480f / 320f, "Taylor Leopold"),
    Photo(Res.drawable.photo_15, 480f / 722f, "Axel Antas-Bergkvist"),
    Photo(Res.drawable.photo_16, 480f / 320f, "Forrest Cavale"),
    Photo(Res.drawable.photo_17, 480f / 717f, "Sebastian Kostrubala"),
    Photo(Res.drawable.photo_18, 480f / 320f, "Austin Ban"),
    Photo(Res.drawable.photo_19, 480f / 720f, "Ben Dumond"),
    Photo(Res.drawable.photo_20, 480f / 319f, "Joren Frielink"),
    Photo(Res.drawable.photo_21, 480f / 720f, "Autumn Mott"),
    Photo(Res.drawable.photo_22, 480f / 320f, "Tomasz Paciorek"),
    Photo(Res.drawable.photo_23, 480f / 720f, "Drew Hays"),
    Photo(Res.drawable.photo_24, 480f / 320f, "Sarah Bürvenich"),
    Photo(Res.drawable.photo_25, 480f / 717f, "Noah Kuhn"),
    Photo(Res.drawable.photo_26, 480f / 360f, "Devan Freeman"),
    Photo(Res.drawable.photo_27, 480f / 720f, "Daniel Roe"),
    Photo(Res.drawable.photo_28, 480f / 320f, "Philippe Wuyts"),
    Photo(Res.drawable.photo_29, 480f / 720f, "Mihail Ribkin"),
    Photo(Res.drawable.photo_30, 480f / 343f, "Jay Ruzesky"),
)
