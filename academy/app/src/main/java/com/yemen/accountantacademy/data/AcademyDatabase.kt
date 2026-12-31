package com.yemen.accountantacademy.data
import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName="attempts")
data class Attempt(@PrimaryKey(autoGenerate=true) val id:Long=0,val questionId:String,val category:String,val selected:Int,val correct:Int,val isCorrect:Boolean,val at:Long=System.currentTimeMillis())
@Dao interface AttemptDao {
 @Insert suspend fun add(a:Attempt)
 @Query("SELECT COUNT(*) FROM attempts") fun total():Flow<Int>
 @Query("SELECT COUNT(*) FROM attempts WHERE isCorrect=1") fun correct():Flow<Int>
 @Query("SELECT COUNT(*) FROM attempts WHERE isCorrect=0") fun wrong():Flow<Int>
 @Query("SELECT COUNT(DISTINCT questionId) FROM attempts") fun practiced():Flow<Int>
}
@Database(entities=[Attempt::class],version=1,exportSchema=false)
abstract class AcademyDatabase:RoomDatabase(){
 abstract fun attempts():AttemptDao
 companion object {
  @Volatile private var instance:AcademyDatabase?=null
  fun get(c:Context):AcademyDatabase=instance?: synchronized(this){
   instance?:Room.databaseBuilder(c.applicationContext,AcademyDatabase::class.java,"practical_accountant.db").build().also{instance=it}
  }
 }
}
