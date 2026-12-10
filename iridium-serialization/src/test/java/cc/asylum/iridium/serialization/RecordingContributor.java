package cc.asylum.iridium.serialization;

import cc.asylum.iridium.codegen.Processing;
import cc.asylum.iridium.serialization.codegen.SerializationContributor;
import cc.asylum.iridium.serialization.codegen.SerializationTargetModel;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

public final class RecordingContributor implements SerializationContributor {

  public static final List<SerializationTargetModel> MODELS = new CopyOnWriteArrayList<>();

  @Override
  public Set<Serializable.Format> formats() {
    return Set.of(Serializable.Format.JSON, Serializable.Format.XML);
  }

  @Override
  public void contribute(final Processing processing, final SerializationTargetModel target) {
    MODELS.add(target);
  }
}
