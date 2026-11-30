package kwee.getmailconfig.newgui;

import javafx.scene.control.ListView;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;

import java.util.function.Function;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.ListChangeListener;

public class ListViewMenuButton<T> extends MenuButton {
  private final ObjectProperty<T> selectedItem = new SimpleObjectProperty<>();

  public ListViewMenuButton(ListView<T> listView, Function<T, String> labelFn) {
    super("Kies...");
    listView.getItems()
        .addListener((ListChangeListener<T>) c -> rebuild(listView, labelFn));
    rebuild(listView, labelFn);
  }

  public ObjectProperty<T> selectedItemProperty() {
    return selectedItem;
  }

  public T getSelectedItem() {
    return selectedItem.get();
  }

  private void rebuild(ListView<T> listView, Function<T, String> labelFn) {
    getItems().clear();
    for (T item : listView.getItems()) {
      MenuItem mi = new MenuItem(labelFn.apply(item));
      mi.setOnAction(e -> {
        selectedItem.set(item); // <-- hier vastleggen
        listView.getSelectionModel().select(item);
        listView.scrollTo(item);
      });
      getItems().add(mi);
    }
  }
}