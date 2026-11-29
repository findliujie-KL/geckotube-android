package com.harmotube.android

import org.junit.Assert.*
import org.junit.Test

class CloneGeometryTest {
    @Test fun openingAndResizingKeepsAllFourEdgesVisible() {
        for(aspect in listOf(16.0/9,4.0/3,9.0/16,2.39)) {
            for((width,height) in listOf(1080 to 2520,505 to 284,320 to 180,800 to 450)) {
                val fit=CloneGeometry.fit(width,height,2.6087f,aspect)!!
                assertTrue(fit.width/2.6087f>=980f)
                assertEquals(aspect,fit.width.toDouble()/fit.height,0.002)
                assertTrue(fit.width*fit.scale<=width+0.001)
                assertTrue(fit.height*fit.scale<=height+0.001)
                assertTrue(kotlin.math.abs(fit.width*fit.scale-width)<0.01 || kotlin.math.abs(fit.height*fit.scale-height)<0.01)
            }
        }
    }
}
