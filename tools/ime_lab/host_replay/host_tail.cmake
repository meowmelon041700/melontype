# Appended to the production CMake prefix in an isolated source snapshot.
# Keep the same Rime patches, plugin source, candidate policy and JNI entrypoints.
set(ONNXRUNTIME_DIR "${HOST_ORT_DIR}")
add_library(onnxruntime SHARED IMPORTED)
set_target_properties(onnxruntime PROPERTIES
  IMPORTED_LOCATION "${HOST_ORT_LIBRARY}"
  INTERFACE_INCLUDE_DIRECTORIES "${CMAKE_SOURCE_DIR}/onnxruntime/include")
target_link_libraries(rime-static "$<LINK_ONLY:onnxruntime>")
target_include_directories(rime-t9-objs PRIVATE "${CMAKE_SOURCE_DIR}/onnxruntime/include")
# host_replay_jni.cc adds host-only JNI entry points (work counters, preset user dictionary).
add_library(rime_jni SHARED librime_jni/rime_jni.cc librime_jni/candidate_policy.cc librime_jni/candidate_pins.cc
  librime_jni/basic_particle_choices.cc librime_jni/mixed_input.cc
  "${HOST_ADAPTER_DIR}/host_replay_jni.cc")
target_compile_definitions(rime_jni PRIVATE RIME_JNI_VERBOSE_LOGGING=0)
target_include_directories(rime_jni PRIVATE
  "${HOST_JNI_INCLUDE}" "${HOST_JNI_INCLUDE}/linux" "${HOST_ADAPTER_DIR}"
  "${CMAKE_SOURCE_DIR}/librime/include" "${CMAKE_SOURCE_DIR}/librime/src"
  "${CMAKE_BINARY_DIR}/librime/src" "${CMAKE_SOURCE_DIR}/librime-t9/src")
target_link_libraries(rime_jni PRIVATE -Wl,--whole-archive rime-static -Wl,--no-whole-archive onnxruntime dl pthread)
set_target_properties(rime_jni PROPERTIES LIBRARY_OUTPUT_DIRECTORY "${CMAKE_BINARY_DIR}/lib"
  BUILD_RPATH "${HOST_ORT_DIR}" INSTALL_RPATH "$ORIGIN")
# Header-only Boost libraries (type_index …) for every compiled Rime/JNI target.
file(GLOB _host_boost_includes "${CMAKE_SOURCE_DIR}/boost/libs/*/include" "${CMAKE_SOURCE_DIR}/boost/libs/numeric/*/include")
function(_host_all_targets dir out)
  get_property(_t DIRECTORY "${dir}" PROPERTY BUILDSYSTEM_TARGETS)
  get_property(_subs DIRECTORY "${dir}" PROPERTY SUBDIRECTORIES)
  foreach(_s ${_subs})
    _host_all_targets("${_s}" _st)
    list(APPEND _t ${_st})
  endforeach()
  set(${out} ${_t} PARENT_SCOPE)
endfunction()
_host_all_targets("${CMAKE_SOURCE_DIR}" _host_targets)
foreach(_tg ${_host_targets})
  get_target_property(_type ${_tg} TYPE)
  if(_type MATCHES "OBJECT_LIBRARY|STATIC_LIBRARY|SHARED_LIBRARY|MODULE_LIBRARY" AND _tg MATCHES "rime")
    target_include_directories(${_tg} PRIVATE ${_host_boost_includes})
  endif()
endforeach()
