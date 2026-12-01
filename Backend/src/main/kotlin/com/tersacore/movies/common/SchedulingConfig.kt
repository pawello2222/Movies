package com.tersacore.movies.common

import org.springframework.context.annotation.Configuration
import org.springframework.scheduling.annotation.EnableScheduling

/** Enables `@Scheduled` background work, such as filling in pending favorite snapshots. */
@EnableScheduling
@Configuration(proxyBeanMethods = false)
class SchedulingConfig
