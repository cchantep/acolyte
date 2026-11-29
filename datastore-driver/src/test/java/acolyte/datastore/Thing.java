package acolyte.datastore;

import java.util.ArrayList;
import java.util.List;

import com.googlecode.objectify.annotation.Entity;
import com.googlecode.objectify.annotation.Id;
import com.googlecode.objectify.annotation.Ignore;
import com.googlecode.objectify.annotation.Index;

@Entity
public class Thing {
    public enum Color { RED, GREEN }

    public static class Address {
        public String city;
        public int zip;

        public Address() {}

        public Address(final String city, final int zip) {
            this.city = city;
            this.zip = zip;
        }
    }

    @Id
    public Long id;

    @Index
    public String name;

    public int count;
    public Color color;
    public List<String> tags = new ArrayList<>();
    public Address address;

    @Ignore
    public String ignored;

    public Thing() {}

    public Thing(final String name) {
        this.name = name;
    }
}
