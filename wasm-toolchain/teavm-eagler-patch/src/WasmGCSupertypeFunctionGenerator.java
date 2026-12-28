/*
 *  Copyright 2024 Alexey Andreev. Licensed under the Apache License, Version 2.0: http://www.apache.org/licenses/LICENSE-2.0
 *  TeaVM's own class, changed for Eaglercraft Online where marked.
 */
package org.teavm.backend.wasm.generate.gc.classes;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import org.teavm.backend.wasm.WasmFunctionTypes;
import org.teavm.backend.wasm.generate.gc.WasmGCNameProvider;
import org.teavm.backend.wasm.model.WasmFunction;
import org.teavm.backend.wasm.model.WasmFunctionType;
import org.teavm.backend.wasm.model.WasmGlobal;
import org.teavm.backend.wasm.model.WasmLocal;
import org.teavm.backend.wasm.model.WasmModule;
import org.teavm.backend.wasm.model.WasmType;
import org.teavm.backend.wasm.model.expression.WasmCallReference;
import org.teavm.backend.wasm.model.expression.WasmConditional;
import org.teavm.backend.wasm.model.expression.WasmExpression;
import org.teavm.backend.wasm.model.expression.WasmGetGlobal;
import org.teavm.backend.wasm.model.expression.WasmGetLocal;
import org.teavm.backend.wasm.model.expression.WasmInt32Constant;
import org.teavm.backend.wasm.model.expression.WasmIntBinary;
import org.teavm.backend.wasm.model.expression.WasmIntBinaryOperation;
import org.teavm.backend.wasm.model.expression.WasmIntType;
import org.teavm.backend.wasm.model.expression.WasmIsNull;
import org.teavm.backend.wasm.model.expression.WasmReferencesEqual;
import org.teavm.backend.wasm.model.expression.WasmSetLocal;
import org.teavm.backend.wasm.model.expression.WasmStructGet;
import org.teavm.model.ValueType;
import java.util.ArrayList;
import org.teavm.model.classes.TagRegistry;

public class WasmGCSupertypeFunctionGenerator implements WasmGCSupertypeFunctionProvider {
   private Map<ValueType, WasmFunction> functions = new HashMap<>();
   private WasmModule module;
   private WasmGCClassGenerator classGenerator;
   private WasmGCNameProvider nameProvider;
   private TagRegistry tagRegistry;
   private WasmFunctionTypes functionTypes;
   private WasmFunctionType functionType;
   private Queue<Runnable> queue;
   private WasmFunction isArrayFunction;

   WasmGCSupertypeFunctionGenerator(
      WasmModule module,
      WasmGCClassGenerator classGenerator,
      WasmGCNameProvider nameProvider,
      TagRegistry tagRegistry,
      WasmFunctionTypes functionTypes,
      Queue<Runnable> queue
   ) {
      this.module = module;
      this.classGenerator = classGenerator;
      this.nameProvider = nameProvider;
      this.tagRegistry = tagRegistry;
      this.functionTypes = functionTypes;
      this.queue = queue;
   }

   public WasmFunction getIsSupertypeFunction(ValueType type) {
      WasmFunction result = this.functions.get(type);
      if (result == null) {
         result = this.generateIsSupertypeFunction(type);
         this.functions.put(type, result);
      }

      return result;
   }

   private WasmFunction generateIsSupertypeFunction(ValueType type) {
      WasmFunction function = new WasmFunction(this.getFunctionType());
      WasmGCClassInfo classClass = this.classGenerator.standardClasses.classClass();
      function.setName(this.nameProvider.topLevel(this.nameProvider.suggestForType(type) + "@isSupertypes"));
      WasmLocal thisVar = new WasmLocal(classClass.getType(), "this");
      WasmLocal subtypeVar = new WasmLocal(classClass.getType(), "subtype");
      function.add(thisVar);
      function.add(subtypeVar);
      this.module.functions.add(function);
      this.queue.add(() -> {
         if (type instanceof ValueType.Object) {
            String className = ((ValueType.Object)type).getClassName();
            this.generateIsClass(subtypeVar, className, function);
         } else {
            assert !(type instanceof ValueType.Array);

            WasmGlobal expected = this.classGenerator.getClassInfo(type).pointer;
            WasmReferencesEqual condition = new WasmReferencesEqual(new WasmGetLocal(subtypeVar), new WasmGetGlobal(expected));
            function.getBody().add(condition);
         }
      });
      return function;
   }

   private void generateIsClass(WasmLocal subtypeVar, String className, WasmFunction function) {
      List<WasmExpression> body = function.getBody();
      List<TagRegistry.Range> ranges = this.tagRegistry.getRanges(className);
      if (ranges.isEmpty()) {
         body.add(new WasmInt32Constant(0));
      } else {
         int tagOffset = this.classGenerator.getClassTagOffset();
         WasmLocal tagVar = new WasmLocal(WasmType.INT32, "tag");
         function.add(tagVar);
         WasmExpression tagExpression = this.getClassField(new WasmGetLocal(subtypeVar), tagOffset);
         body.add(new WasmSetLocal(tagVar, tagExpression));
         ranges.sort(Comparator.comparingInt(range -> range.lower));
         // Eaglercraft Online: looks in the middle first. Stock TeaVM compares with every range one after another.
         List<Integer> borders = new ArrayList<>();
         for (TagRegistry.Range range : ranges) {
            borders.add(range.lower);
            borders.add(range.upper);
         }
         body.add(this.search(tagVar, borders, 0, borders.size()));
      }
   }

   /** 1 if an odd number of the borders is not above the tag. The answer lies between the borders "from" and "to". */
   private WasmExpression search(WasmLocal tag, List<Integer> borders, int from, int to) {
      if (from == to) {
         return new WasmInt32Constant(from & 1);
      }
      int middle = (from + to) >>> 1;
      WasmConditional result = new WasmConditional(
         new WasmIntBinary(WasmIntType.INT32, WasmIntBinaryOperation.LT_SIGNED, new WasmGetLocal(tag), new WasmInt32Constant(borders.get(middle))));
      result.setType(WasmType.INT32.asBlock());
      result.getThenBlock().getBody().add(this.search(tag, borders, from, middle));
      result.getElseBlock().getBody().add(this.search(tag, borders, middle + 1, to));
      return result;
   }

   WasmFunction getIsArraySupertypeFunction() {
      if (this.isArrayFunction != null) {
         return this.isArrayFunction;
      } else {
         WasmFunction function = new WasmFunction(this.getFunctionType());
         this.isArrayFunction = function;
         this.module.functions.add(function);
         WasmGCClassInfo classClass = this.classGenerator.standardClasses.classClass();
         function.setName(this.nameProvider.topLevel("teavm@isArrayType"));
         WasmLocal thisVar = new WasmLocal(classClass.getType(), "this");
         WasmLocal subtypeVar = new WasmLocal(classClass.getType(), "subtype");
         function.add(thisVar);
         function.add(subtypeVar);
         int itemOffset = this.classGenerator.getClassArrayItemOffset();
         function.getBody().add(new WasmSetLocal(subtypeVar, this.getClassField(new WasmGetLocal(subtypeVar), itemOffset)));
         WasmConditional itemTest = new WasmConditional(new WasmIsNull(new WasmGetLocal(subtypeVar)));
         itemTest.setType(WasmType.INT32.asBlock());
         itemTest.getThenBlock().getBody().add(new WasmInt32Constant(0));
         function.getBody().add(new WasmSetLocal(thisVar, this.getClassField(new WasmGetLocal(thisVar), itemOffset)));
         WasmFunctionType functionType = this.functionTypes.of(WasmType.INT32, new WasmType[]{classClass.getType(), classClass.getType()});
         WasmStructGet functionRef = new WasmStructGet(
            classClass.getStructure(), new WasmGetLocal(thisVar), this.classGenerator.getClassSupertypeFunctionOffset()
         );
         WasmCallReference delegateToItem = new WasmCallReference(
            functionRef, functionType, new WasmExpression[]{new WasmGetLocal(thisVar), new WasmGetLocal(subtypeVar)}
         );
         itemTest.getElseBlock().getBody().add(delegateToItem);
         function.getBody().add(itemTest);
         return function;
      }
   }

   public WasmFunctionType getFunctionType() {
      if (this.functionType == null) {
         WasmGCClassInfo classClass = this.classGenerator.standardClasses.classClass();
         this.functionType = this.functionTypes.of(WasmType.INT32, new WasmType[]{classClass.getType(), classClass.getType()});
      }

      return this.functionType;
   }

   private WasmExpression getClassField(WasmExpression instance, int fieldIndex) {
      return new WasmStructGet(this.classGenerator.standardClasses.classClass().getStructure(), instance, fieldIndex);
   }
}
