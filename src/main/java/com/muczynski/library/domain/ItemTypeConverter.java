/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.domain;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** Stores item type keys in lowercase. A blank column is literature. */
@Converter
public class ItemTypeConverter implements AttributeConverter<ItemType, String> {
    @Override
    public String convertToDatabaseColumn(ItemType value) {
        return ItemType.orLiterature(value).getKey();
    }

    @Override
    public ItemType convertToEntityAttribute(String value) {
        if (value == null || value.isBlank()) {
            return ItemType.LITERATURE;
        }
        return ItemType.fromString(value);
    }
}
