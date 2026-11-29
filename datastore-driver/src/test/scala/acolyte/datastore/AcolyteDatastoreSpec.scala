package acolyte.datastore

import com.google.cloud.datastore.{
  DatastoreException,
  DatastoreReaderWriter,
  Datastore,
  Entity,
  Key,
  Query
}

import org.specs2.mutable.Specification

object AcolyteDatastoreSpec extends Specification {
  "Acolyte datastore".title

  val key = Key.newBuilder("project", "Form", "f1").build()
  val entity = Entity.newBuilder(key).set("label", "Foo").build()

  def drain[T](it: java.util.Iterator[T]): List[T] =
    if (it.hasNext) it.next() :: drain(it) else Nil

  "Get" should {
    "return the declared entity" in {
      val ds = AcolyteDatastore.builder().onGet(_ == key, _ => entity).build()

      ds.get(key) must_=== entity
    }

    "return null for a declared absent key" in {
      val ds = AcolyteDatastore.builder().onGet(_ => true, _ => null).build()

      ds.get(key) must beNull
    }

    "fail when no case matches" in {
      AcolyteDatastore.builder().build().get(key) must throwA[DatastoreException]
    }
  }

  "Query" should {
    "return the declared entities" in {
      val query = Query.newEntityQueryBuilder().setKind("Form").build()
      val ds = AcolyteDatastore.builder().onQuery(_ => true, _ => java.util.Arrays.asList(entity)).build()

      drain(ds.run(query)) must_=== List(entity)
    }
  }

  "Update" should {
    "propagate a declared failure" in {
      val ds = AcolyteDatastore.builder()
        .onUpdate(_ => true, _ => throw new DatastoreException(409, "conflict", "conflict"))
        .build()

      ds.update(entity) must throwA[DatastoreException]
    }
  }

  "Delete" should {
    "fail when no case matches" in {
      AcolyteDatastore.builder().build().delete(key) must throwA[DatastoreException]
    }
  }

  "Transaction" should {
    "commit with the commit callback" in {
      var committed = 0
      val ds = AcolyteDatastore.builder()
        .onGet(_ => true, _ => entity)
        .onCommit(_ => committed += 1)
        .build()

      val got = ds.runInTransaction(new Datastore.TransactionCallable[Entity] {
        def run(tx: DatastoreReaderWriter): Entity = tx.get(key)
      })

      (got must_=== entity) and (committed must_=== 1)
    }

    "roll back and wrap failure with the cause" in {
      var rolledBack = 0
      val ds = AcolyteDatastore.builder()
        .onRollback(_ => rolledBack += 1)
        .build()

      val failure = ds.runInTransaction(new Datastore.TransactionCallable[Entity] {
        def run(tx: DatastoreReaderWriter): Entity =
          throw new IllegalStateException("_boom")
      }) must throwA[DatastoreException].like {
        case e => e.getCause must beAnInstanceOf[IllegalStateException]
      }

      (rolledBack must_=== 1) and failure
    }

    "reject use after commit" in {
      val tx = AcolyteDatastore.builder().onGet(_ => true, _ => entity).build().newTransaction()
      tx.commit()

      tx.get(key) must throwA[DatastoreException]
    }
  }
}
