package cc.asylum.iridium.web.controller;

import cc.asylum.iridium.web.response.ResponseType;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.CLASS)
public @interface Produces {

  ResponseType value() default ResponseType.JSON;
}
