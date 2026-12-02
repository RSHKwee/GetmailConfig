package kwee.getmailconfig.newgui;

import java.io.File;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import javafx.beans.property.*;
import java.nio.file.Path;
import java.nio.file.Paths;

public class ConfigEntry {

  private final StringProperty template = new SimpleStringProperty("");
  private final StringProperty output = new SimpleStringProperty("");
  private final BooleanProperty eenBestand = new SimpleBooleanProperty(true);

  public ConfigEntry() {
  }

  public ConfigEntry(String template, String output, boolean eenBestand) {
    this.template.set(template == null ? "" : template);
    this.output.set(output == null ? "" : output);
    this.eenBestand.set(eenBestand);
  }

  @JsonIgnore
  public StringProperty templateProperty() {
    return template;
  }

  @JsonIgnore
  public StringProperty outputProperty() {
    return output;
  }

  @JsonIgnore
  public BooleanProperty eenBestandProperty() {
    return eenBestand;
  }

  public String getTemplate() {
    return template.get();
  }

  public void setTemplate(String v) {
    template.set(v == null ? "" : v);
  }

  public String getOutput() {
    return output.get();
  }

  public void setOutput(String v) {
    output.set(v == null ? "" : v);
  }

  public boolean isEenBestand() {
    return eenBestand.get();
  }

  public void setEenBestand(boolean v) {
    eenBestand.set(v);
  }

  @JsonIgnore
  public String getName() {
    String pad = getTemplate();
    if (pad == null || pad.isBlank()) {
      return "";
    }
    try {
      Path p = Paths.get(pad);
      Path fn = p.getFileName();
      return fn == null ? pad : fn.toString();
    } catch (Exception ex) {
      return pad;
    }
  }

  public static String defaultOutputVoor(String templatePad) {
    if (templatePad == null || templatePad.isBlank()) {
      return "";
    }
    String base = new File(templatePad).getName();
    int dot = base.lastIndexOf('.');
    if (dot > 0) {
      base = base.substring(0, dot);
    }
    return base + ".txt";
  }

  // --- Jackson ---

  @JsonProperty("template")
  private String jsonTemplate() {
    return template.get();
  }

  @JsonProperty("template")
  private void jsonTemplate(String v) {
    template.set(v == null ? "" : v);
  }

  @JsonProperty("output")
  private String jsonOutput() {
    return output.get();
  }

  @JsonProperty("output")
  private void jsonOutput(String v) {
    output.set(v == null ? "" : v);
  }

  @JsonProperty("eenBestand")
  private boolean jsonEenBestand() {
    return eenBestand.get();
  }

  @JsonProperty("eenBestand")
  private void jsonEenBestand(boolean v) {
    eenBestand.set(v);
  }

  @Override
  public String toString() {
    return getName();
  }
}