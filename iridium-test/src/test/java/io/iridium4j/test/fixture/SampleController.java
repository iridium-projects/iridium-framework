package io.iridium4j.test.fixture;

import io.iridium4j.web.controller.RestController;
import io.iridium4j.web.controller.mapping.GET;
import io.iridium4j.web.controller.parameter.PathVariable;
import io.iridium4j.web.response.Response;

@RestController("/sample")
public final class SampleController {

  private final SampleService service;

  public SampleController(final SampleService service) {
    this.service = service;
  }

  @GET("/greet/{name}")
  public Response<String> greet(@PathVariable("name") final String name) {
    return Response.ok(this.service.greet(name));
  }
}
