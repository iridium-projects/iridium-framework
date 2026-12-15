package cc.asylum.iridium.core.processor;

import javax.lang.model.element.Name;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public final class Mirrors {

  private Mirrors() {
  }

  public static Name name(final String value) {
    final Name name = mock(Name.class);
    when(name.toString()).thenAnswer(_ -> value);
    when(name.contentEquals(value)).thenAnswer(_ -> true);
    when(name.contentEquals(org.mockito.ArgumentMatchers.any(CharSequence.class)))
      .thenAnswer(invocation -> value.contentEquals(invocation.getArgument(0, CharSequence.class)));
    return name;
  }

  public static TypeMirror declared(final String qualified) {
    final DeclaredType type = mock(DeclaredType.class);
    final TypeElement element = mock(TypeElement.class);
    when(type.getKind()).thenAnswer(_ -> TypeKind.DECLARED);
    when(type.toString()).thenAnswer(_ -> qualified);
    when(element.getQualifiedName()).thenAnswer(_ -> name(qualified));
    when(type.asElement()).thenAnswer(_ -> element);
    when(type.getTypeArguments()).thenAnswer(_ -> List.of());
    return type;
  }

  public static TypeMirror primitive(final TypeKind kind) {
    final TypeMirror type = mock(TypeMirror.class);
    when(type.getKind()).thenAnswer(_ -> kind);
    when(type.toString()).thenAnswer(_ -> kind.name().toLowerCase());
    return type;
  }

  public static TypeMirror array(final TypeMirror component) {
    final javax.lang.model.type.ArrayType type = mock(javax.lang.model.type.ArrayType.class);
    when(type.getKind()).thenAnswer(_ -> TypeKind.ARRAY);
    when(type.getComponentType()).thenAnswer(_ -> component);
    when(type.toString()).thenAnswer(_ -> component + "[]");
    return type;
  }
}
