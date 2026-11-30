package kwee.getmailconfig.newgui;

import javafx.scene.control.ListView;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;

import java.util.function.Function;

import javafx.collections.ListChangeListener;

public class ListViewMenuButton<T> extends MenuButton {

  public ListViewMenuButton(ListView<T> listView, Function<T, String> labelFn) {
    super("Kies...");
    listView.getItems()
        .addListener((ListChangeListener<T>) c -> rebuild(listView, labelFn));
    rebuild(listView, labelFn);
  }

  private void rebuild(ListView<T> listView, Function<T, String> labelFn) {
    getItems().clear();
    for (T item : listView.getItems()) {
      MenuItem mi = new MenuItem(labelFn.apply(item));
      mi.setOnAction(e -> {
        listView.getSelectionModel().select(item);
        listView.scrollTo(item);
      });
      getItems().add(mi);
    }
  }
}
