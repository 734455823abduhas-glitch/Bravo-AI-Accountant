package com.yemen.accountantacademy
import com.yemen.accountantacademy.content.Bank
import org.junit.Assert.assertTrue
import org.junit.Test
class QuestionBankTest {
 @Test fun questionsAreComplete(){assertTrue(Bank.qs.isNotEmpty());Bank.qs.forEach{assertTrue(it.options.size==4);assertTrue(it.answer in it.options.indices);assertTrue(it.why.isNotBlank());assertTrue(it.action.isNotBlank())}}
 @Test fun allCategoriesHaveQuestions(){Bank.categories.forEach{(id,_)->assertTrue(Bank.qs.any{it.cat==id})}}
}
