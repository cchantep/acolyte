package acolyte.jdbc

import java.sql.SQLException

import acolyte.jdbc.AcolyteDSL.{
  connection,
  debuging,
  handleStatement,
  handleTransaction
}

object TransactionDebugSpec extends org.specs2.mutable.Specification {
  "Transaction handler".title

  "Commit" should {
    "invoke the commit callback" in {
      @volatile var commits = 0
      val con = connection(
        handleStatement,
        handleTransaction((_: java.sql.Connection) => { commits += 1 }, _ => ())
      )

      con.setAutoCommit(false)
      con.commit()
      commits aka "commit count" must_=== 1
    }
  }

  "Rollback" should {
    "invoke the rollback callback" in {
      @volatile var rollbacks = 0
      val con = connection(
        handleStatement,
        handleTransaction(_ => (), (_: java.sql.Connection) => { rollbacks += 1 })
      )

      con.setAutoCommit(false)
      con.rollback()
      rollbacks aka "rollback count" must_=== 1
    }
  }

  "Debuging" should {
    "print executed queries and not fail" in {
      var printed = List.empty[String]

      debuging(
        (sql: String, _: java.util.List[StatementHandler.Parameter]) => {
          printed = printed :+ sql
        },
        (con: java.sql.Connection) => {
          con.prepareStatement("SELECT * FROM Test").executeQuery()
        }
      )

      printed aka "printed queries" must_=== List("SELECT * FROM Test")
    }

    "rethrow an error raised by the printer" in {
      debuging(
        (_: String, _: java.util.List[StatementHandler.Parameter]) => {
          throw new IllegalStateException("_printer")
        },
        (con: java.sql.Connection) => {
          con.prepareStatement("SELECT 1").executeQuery()
        }
      ) must throwA[SQLException].like {
        case e => e.getCause must beAnInstanceOf[IllegalStateException]
      }
    }
  }
}
