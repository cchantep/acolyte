package acolyte.datastore;

import com.googlecode.objectify.annotation.Entity;
import com.googlecode.objectify.annotation.Id;
import com.googlecode.objectify.annotation.Index;

@Entity
public class Person {
    @Id
    public Long id;

    @Index
    public String name;

    public Person() {}

    public Person(final Long id, final String name) {
        this.id = id;
        this.name = name;
    }
}
