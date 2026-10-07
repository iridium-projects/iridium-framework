package cc.asylum.iridium.event.worker;

import cc.asylum.iridium.event.EventDefinition;

public record EventDelivery<E>(EventDefinition<E> definition, E event) {

  public void dispatch() {
    definition.dispatch(event);
  }
}
