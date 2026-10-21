// ✦ Prueba 1 de Turnip: la GPU dibuja el conjunto de Mandelbrot del tamaño de
// la pantalla del RedMagic. Después el procesador hace la misma cuenta y se
// comparan los dos resultados píxel por píxel. Guarda el dibujo de la GPU en PNG.
//
// Uso: ./prueba mandelbrot.spv dibujo.png  (lo compila y lo corre turnip.sh probar)

#include <vulkan/vulkan.h>
#include <zlib.h>
#include <math.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>

#define ANCHO 1216
#define ALTO 2688
#define VUELTAS 500

#define VK(x) do { VkResult r_ = (x); \
  if (r_ != VK_SUCCESS) { fprintf(stderr, "✗ %s falló (%d)\n", #x, r_); exit(1); } } while (0)

static double ahora_ms(void) {
  struct timespec t;
  clock_gettime(CLOCK_MONOTONIC, &t);
  return t.tv_sec * 1e3 + t.tv_nsec / 1e6;
}

static void *leer_archivo(const char *ruta, size_t *largo) {
  FILE *f = fopen(ruta, "rb");
  if (!f) { perror(ruta); exit(1); }
  fseek(f, 0, SEEK_END);
  *largo = ftell(f);
  rewind(f);
  void *datos = malloc(*largo);
  if (fread(datos, 1, *largo, f) != *largo) { perror(ruta); exit(1); }
  fclose(f);
  return datos;
}

// --- La misma cuenta que mandelbrot.comp, pero en el procesador ---

static float mezclar(float a, float b, float t) { return a * (1.0f - t) + b * t; }

static uint32_t pixel_cpu(int x, int y) {
  float paso = 2.5f / ANCHO;
  float re = -0.75f + ((float)y - ALTO * 0.5f) * paso;
  float im = ((float)x - ANCHO * 0.5f) * paso;

  float zr = 0.0f, zi = 0.0f;
  unsigned n = 0;
  while (n < VUELTAS && zr * zr + zi * zi < 256.0f) {
    float t = zr * zr - zi * zi + re;
    zi = 2.0f * zr * zi + im;
    zr = t;
    n++;
  }
  if (n == VUELTAS) return 0xff000000u;

  float suave = n + 1.0f - log2f(log2f(zr * zr + zi * zi) * 0.5f);
  float t = sqrtf(fminf(fmaxf(suave / 100.0f, 0.0f), 1.0f));
  const float fondo[3] = { 0.02f, 0.05f, 0.02f };
  const float verde[3] = { 0.212f, 0.486f, 0.169f };
  const float amarillo[3] = { 1.0f, 0.871f, 0.0f };
  uint32_t px = 0xff000000u;
  for (int i = 0; i < 3; i++) {
    float c = t < 0.5f ? mezclar(fondo[i], verde[i], t * 2.0f)
                       : mezclar(verde[i], amarillo[i], t * 2.0f - 1.0f);
    px |= (uint32_t)(c * 255.0f + 0.5f) << (8 * i);
  }
  return px;
}

// --- PNG mínimo: cabecera, datos comprimidos con zlib y cierre ---

static void escribir_32(FILE *f, uint32_t v) {
  unsigned char b[4] = { v >> 24, v >> 16, v >> 8, v };
  fwrite(b, 1, 4, f);
}

static void trozo(FILE *f, const char *tipo, const unsigned char *datos, uint32_t largo) {
  escribir_32(f, largo);
  fwrite(tipo, 1, 4, f);
  if (largo) fwrite(datos, 1, largo, f);
  uLong crc = crc32(0, (const Bytef *)tipo, 4);
  if (largo) crc = crc32(crc, datos, largo);
  escribir_32(f, (uint32_t)crc);
}

static void guardar_png(const char *ruta, const uint32_t *px) {
  size_t fila = 1 + (size_t)ANCHO * 4;
  size_t crudo_largo = fila * ALTO;
  unsigned char *crudo = malloc(crudo_largo);
  for (int y = 0; y < ALTO; y++) {
    crudo[y * fila] = 0;  // sin filtro
    memcpy(crudo + y * fila + 1, px + (size_t)y * ANCHO, (size_t)ANCHO * 4);
  }
  uLongf comp_largo = compressBound(crudo_largo);
  unsigned char *comp = malloc(comp_largo);
  if (compress2(comp, &comp_largo, crudo, crudo_largo, 6) != Z_OK) { fprintf(stderr, "✗ zlib\n"); exit(1); }

  FILE *f = fopen(ruta, "wb");
  if (!f) { perror(ruta); exit(1); }
  fwrite("\x89PNG\r\n\x1a\n", 1, 8, f);
  unsigned char ihdr[13] = { ANCHO >> 24, ANCHO >> 16, ANCHO >> 8, ANCHO & 0xff,
                             ALTO >> 24, ALTO >> 16, ALTO >> 8, ALTO & 0xff,
                             8, 6, 0, 0, 0 };  // 8 bits, RGBA
  trozo(f, "IHDR", ihdr, 13);
  trozo(f, "IDAT", comp, (uint32_t)comp_largo);
  trozo(f, "IEND", NULL, 0);
  fclose(f);
  free(crudo);
  free(comp);
}

int main(int argc, char **argv) {
  if (argc != 3) { fprintf(stderr, "uso: %s mandelbrot.spv dibujo.png\n", argv[0]); return 1; }
  const VkDeviceSize tamano = (VkDeviceSize)ANCHO * ALTO * 4;

  // Instancia, GPU y una cola que sepa calcular.
  VkApplicationInfo app = { .sType = VK_STRUCTURE_TYPE_APPLICATION_INFO,
                            .pApplicationName = "prueba-turnip", .apiVersion = VK_API_VERSION_1_1 };
  VkInstanceCreateInfo ici = { .sType = VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO, .pApplicationInfo = &app };
  VkInstance instancia;
  VK(vkCreateInstance(&ici, NULL, &instancia));

  uint32_t cuantas = 1;
  VkPhysicalDevice gpu;
  VkResult r = vkEnumeratePhysicalDevices(instancia, &cuantas, &gpu);
  if ((r != VK_SUCCESS && r != VK_INCOMPLETE) || cuantas == 0) { fprintf(stderr, "✗ no hay GPU\n"); return 1; }
  VkPhysicalDeviceProperties props;
  vkGetPhysicalDeviceProperties(gpu, &props);
  printf("GPU: %s\n", props.deviceName);

  uint32_t nfamilias = 0;
  vkGetPhysicalDeviceQueueFamilyProperties(gpu, &nfamilias, NULL);
  VkQueueFamilyProperties familias[16];
  if (nfamilias > 16) nfamilias = 16;
  vkGetPhysicalDeviceQueueFamilyProperties(gpu, &nfamilias, familias);
  uint32_t familia = UINT32_MAX;
  for (uint32_t i = 0; i < nfamilias; i++)
    if (familias[i].queueFlags & VK_QUEUE_COMPUTE_BIT) { familia = i; break; }
  if (familia == UINT32_MAX) { fprintf(stderr, "✗ ninguna cola calcula\n"); return 1; }

  float prioridad = 1.0f;
  VkDeviceQueueCreateInfo qci = { .sType = VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO,
                                  .queueFamilyIndex = familia, .queueCount = 1, .pQueuePriorities = &prioridad };
  VkDeviceCreateInfo dci = { .sType = VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO,
                             .queueCreateInfoCount = 1, .pQueueCreateInfos = &qci };
  VkDevice disp;
  VK(vkCreateDevice(gpu, &dci, NULL, &disp));
  VkQueue cola;
  vkGetDeviceQueue(disp, familia, 0, &cola);

  // Un buffer donde la GPU escribe y el procesador puede leer.
  VkBufferCreateInfo bci = { .sType = VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO, .size = tamano,
                             .usage = VK_BUFFER_USAGE_STORAGE_BUFFER_BIT,
                             .sharingMode = VK_SHARING_MODE_EXCLUSIVE };
  VkBuffer buffer;
  VK(vkCreateBuffer(disp, &bci, NULL, &buffer));
  VkMemoryRequirements req;
  vkGetBufferMemoryRequirements(disp, buffer, &req);
  VkPhysicalDeviceMemoryProperties mem;
  vkGetPhysicalDeviceMemoryProperties(gpu, &mem);
  const VkMemoryPropertyFlags visible = VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT;
  uint32_t tipo = UINT32_MAX;
  for (uint32_t i = 0; i < mem.memoryTypeCount; i++) {
    VkMemoryPropertyFlags f = mem.memoryTypes[i].propertyFlags;
    if (!(req.memoryTypeBits & (1u << i)) || (f & visible) != visible) continue;
    if (tipo == UINT32_MAX || (f & VK_MEMORY_PROPERTY_HOST_CACHED_BIT)) tipo = i;
  }
  if (tipo == UINT32_MAX) { fprintf(stderr, "✗ no hay memoria compartida\n"); return 1; }
  VkMemoryAllocateInfo mai = { .sType = VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO,
                               .allocationSize = req.size, .memoryTypeIndex = tipo };
  VkDeviceMemory memoria;
  VK(vkAllocateMemory(disp, &mai, NULL, &memoria));
  VK(vkBindBufferMemory(disp, buffer, memoria, 0));

  // El shader y todo lo que lo conecta con el buffer.
  size_t spv_largo;
  uint32_t *spv = leer_archivo(argv[1], &spv_largo);
  VkShaderModuleCreateInfo smci = { .sType = VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO,
                                    .codeSize = spv_largo, .pCode = spv };
  VkShaderModule shader;
  VK(vkCreateShaderModule(disp, &smci, NULL, &shader));

  VkDescriptorSetLayoutBinding enlace = { .binding = 0, .descriptorType = VK_DESCRIPTOR_TYPE_STORAGE_BUFFER,
                                          .descriptorCount = 1, .stageFlags = VK_SHADER_STAGE_COMPUTE_BIT };
  VkDescriptorSetLayoutCreateInfo dslci = { .sType = VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO,
                                            .bindingCount = 1, .pBindings = &enlace };
  VkDescriptorSetLayout dsl;
  VK(vkCreateDescriptorSetLayout(disp, &dslci, NULL, &dsl));
  VkPushConstantRange pcr = { .stageFlags = VK_SHADER_STAGE_COMPUTE_BIT, .size = 3 * sizeof(uint32_t) };
  VkPipelineLayoutCreateInfo plci = { .sType = VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO,
                                      .setLayoutCount = 1, .pSetLayouts = &dsl,
                                      .pushConstantRangeCount = 1, .pPushConstantRanges = &pcr };
  VkPipelineLayout pl;
  VK(vkCreatePipelineLayout(disp, &plci, NULL, &pl));
  VkComputePipelineCreateInfo cpci = { .sType = VK_STRUCTURE_TYPE_COMPUTE_PIPELINE_CREATE_INFO,
    .stage = { .sType = VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO,
               .stage = VK_SHADER_STAGE_COMPUTE_BIT, .module = shader, .pName = "main" },
    .layout = pl };
  VkPipeline pipeline;
  VK(vkCreateComputePipelines(disp, VK_NULL_HANDLE, 1, &cpci, NULL, &pipeline));

  VkDescriptorPoolSize dps = { .type = VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, .descriptorCount = 1 };
  VkDescriptorPoolCreateInfo dpci = { .sType = VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO,
                                      .maxSets = 1, .poolSizeCount = 1, .pPoolSizes = &dps };
  VkDescriptorPool dp;
  VK(vkCreateDescriptorPool(disp, &dpci, NULL, &dp));
  VkDescriptorSetAllocateInfo dsai = { .sType = VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO,
                                       .descriptorPool = dp, .descriptorSetCount = 1, .pSetLayouts = &dsl };
  VkDescriptorSet ds;
  VK(vkAllocateDescriptorSets(disp, &dsai, &ds));
  VkDescriptorBufferInfo dbi = { .buffer = buffer, .range = tamano };
  VkWriteDescriptorSet wds = { .sType = VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET, .dstSet = ds,
                               .descriptorCount = 1, .descriptorType = VK_DESCRIPTOR_TYPE_STORAGE_BUFFER,
                               .pBufferInfo = &dbi };
  vkUpdateDescriptorSets(disp, 1, &wds, 0, NULL);

  // La orden: un hilo por píxel, en grupos de 8×8.
  VkCommandPoolCreateInfo cpi = { .sType = VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO, .queueFamilyIndex = familia };
  VkCommandPool cp;
  VK(vkCreateCommandPool(disp, &cpi, NULL, &cp));
  VkCommandBufferAllocateInfo cbai = { .sType = VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO,
                                       .commandPool = cp, .level = VK_COMMAND_BUFFER_LEVEL_PRIMARY,
                                       .commandBufferCount = 1 };
  VkCommandBuffer cb;
  VK(vkAllocateCommandBuffers(disp, &cbai, &cb));
  VkCommandBufferBeginInfo cbbi = { .sType = VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO };
  VK(vkBeginCommandBuffer(cb, &cbbi));
  vkCmdBindPipeline(cb, VK_PIPELINE_BIND_POINT_COMPUTE, pipeline);
  vkCmdBindDescriptorSets(cb, VK_PIPELINE_BIND_POINT_COMPUTE, pl, 0, 1, &ds, 0, NULL);
  uint32_t datos[3] = { ANCHO, ALTO, VUELTAS };
  vkCmdPushConstants(cb, pl, VK_SHADER_STAGE_COMPUTE_BIT, 0, sizeof datos, datos);
  vkCmdDispatch(cb, (ANCHO + 7) / 8, (ALTO + 7) / 8, 1);
  VkMemoryBarrier barrera = { .sType = VK_STRUCTURE_TYPE_MEMORY_BARRIER,
                              .srcAccessMask = VK_ACCESS_SHADER_WRITE_BIT, .dstAccessMask = VK_ACCESS_HOST_READ_BIT };
  vkCmdPipelineBarrier(cb, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_HOST_BIT,
                       0, 1, &barrera, 0, NULL, 0, NULL);
  VK(vkEndCommandBuffer(cb));

  VkFenceCreateInfo fci = { .sType = VK_STRUCTURE_TYPE_FENCE_CREATE_INFO };
  VkFence listo;
  VK(vkCreateFence(disp, &fci, NULL, &listo));
  VkSubmitInfo si = { .sType = VK_STRUCTURE_TYPE_SUBMIT_INFO, .commandBufferCount = 1, .pCommandBuffers = &cb };

  // Dos pasadas: la primera calienta, la segunda es la que se mide.
  double ms_gpu = 0;
  for (int vez = 0; vez < 2; vez++) {
    double t0 = ahora_ms();
    VK(vkQueueSubmit(cola, 1, &si, listo));
    VK(vkWaitForFences(disp, 1, &listo, VK_TRUE, 10ull * 1000 * 1000 * 1000));
    ms_gpu = ahora_ms() - t0;
    VK(vkResetFences(disp, 1, &listo));
  }
  printf("GPU: %.1f ms para %d píxeles\n", ms_gpu, ANCHO * ALTO);

  uint32_t *de_gpu = malloc(tamano);
  void *mapa;
  VK(vkMapMemory(disp, memoria, 0, tamano, 0, &mapa));
  memcpy(de_gpu, mapa, tamano);
  vkUnmapMemory(disp, memoria);

  // El procesador hace la misma cuenta, con un solo núcleo.
  uint32_t *de_cpu = malloc(tamano);
  double t0 = ahora_ms();
  for (int y = 0; y < ALTO; y++)
    for (int x = 0; x < ANCHO; x++)
      de_cpu[(size_t)y * ANCHO + x] = pixel_cpu(x, y);
  double ms_cpu = ahora_ms() - t0;
  printf("Procesador (1 núcleo): %.1f ms\n", ms_cpu);

  // Comparación: puede haber diferencias mínimas en el borde del conjunto,
  // porque la GPU redondea algunas cuentas distinto. Más de 3 de diferencia
  // en un canal cuenta como píxel distinto.
  size_t iguales = 0, total = (size_t)ANCHO * ALTO;
  for (size_t i = 0; i < total; i++) {
    int igual = 1;
    for (int c = 0; c < 3; c++) {
      int a = (de_gpu[i] >> (8 * c)) & 0xff, b = (de_cpu[i] >> (8 * c)) & 0xff;
      if (abs(a - b) > 3) igual = 0;
    }
    iguales += igual;
  }
  printf("Coinciden: %.3f %% de los píxeles (%zu de %zu)\n", 100.0 * iguales / total, iguales, total);
  printf("La GPU fue %.0f veces más rápida\n", ms_cpu / ms_gpu);

  guardar_png(argv[2], de_gpu);
  printf("Dibujo guardado en %s\n", argv[2]);

  vkDestroyFence(disp, listo, NULL);
  vkDestroyCommandPool(disp, cp, NULL);
  vkDestroyDescriptorPool(disp, dp, NULL);
  vkDestroyPipeline(disp, pipeline, NULL);
  vkDestroyPipelineLayout(disp, pl, NULL);
  vkDestroyDescriptorSetLayout(disp, dsl, NULL);
  vkDestroyShaderModule(disp, shader, NULL);
  vkDestroyBuffer(disp, buffer, NULL);
  vkFreeMemory(disp, memoria, NULL);
  vkDestroyDevice(disp, NULL);
  vkDestroyInstance(instancia, NULL);
  free(de_gpu);
  free(de_cpu);
  free(spv);
  return iguales * 100 >= total * 99 ? 0 : 2;
}
