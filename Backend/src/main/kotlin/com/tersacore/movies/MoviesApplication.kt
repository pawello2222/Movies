package com.tersacore.movies

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.context.properties.ConfigurationPropertiesScan
import org.springframework.boot.runApplication

@SpringBootApplication
@ConfigurationPropertiesScan
class MoviesApplication

fun main(args: Array<String>) {
    runApplication<MoviesApplication>(*args)
}
