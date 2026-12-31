package com.yemen.accountantacademy
import com.yemen.accountantacademy.content.Bank
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestionBankTest {
 @Test fun questionsAreComplete(){
  assertTrue("The expanded academy should contain at least 60 practical cases",Bank.qs.size>=60)
  Bank.qs.forEach{
   assertTrue("Four choices required: ${it.id}",it.options.size==4)
   assertTrue("Answer index invalid: ${it.id}",it.answer in it.options.indices)
   assertTrue("Missing explanation: ${it.id}",it.why.isNotBlank())
   assertTrue("Missing practical action: ${it.id}",it.action.isNotBlank())
   assertFalse("Missing case narrative: ${it.id}",it.case.isBlank())
   assertFalse("Missing document type: ${it.id}",it.documentType.isBlank())
   assertFalse("Missing risk level: ${it.id}",it.riskLevel.isBlank())
   assertTrue("At least one supporting document expected: ${it.id}",it.docs.isNotEmpty())
  }
 }
 @Test fun questionIdsAreUnique(){
  assertEquals(Bank.qs.size,Bank.qs.map{it.id}.distinct().size)
 }
 @Test fun allCategoriesHaveQuestions(){
  Bank.categories.forEach{(id,_)->assertTrue("Empty category: $id",Bank.qs.any{it.cat==id})}
 }
 @Test fun everyQuestionUsesKnownCategory(){
  val ids=Bank.categories.map{it.first}.toSet()
  Bank.qs.forEach{assertTrue("Unknown category: ${it.cat}",it.cat in ids)}
 }
}
