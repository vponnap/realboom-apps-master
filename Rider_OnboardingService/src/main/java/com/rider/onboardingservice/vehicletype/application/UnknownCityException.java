package com.rider.onboardingservice.vehicletype.application;

import com.rider.onboardingservice.exception.NotFoundException;

/** Config does not know the city the form was asked for (404). */
public class UnknownCityException extends NotFoundException {

    public UnknownCityException(String cityCode) {
        super("City " + cityCode + " not found");
    }
}
