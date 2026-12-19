package com.tbd.testament.documents.recognition.validators

import com.tbd.testament.documents.recognition.FieldValidator

class OneOfValidator<T : Any>(allowedValues: Collection<T>) : FieldValidator<T> {
    private val allowedValues = allowedValues.toSet()

    override fun isValid(value: T) = value in allowedValues
}
