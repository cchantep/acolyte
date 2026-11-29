package acolyte.datastore;

import com.googlecode.objectify.Key;
import com.googlecode.objectify.annotation.Entity;
import com.googlecode.objectify.annotation.Id;
import com.googlecode.objectify.annotation.Parent;

@Entity
public class Child {
    @Id
    public String label;

    @Parent
    public Key<Thing> parent;

    public Child() {}

    public Child(final Key<Thing> parent, final String label) {
        this.parent = parent;
        this.label = label;
    }
}
